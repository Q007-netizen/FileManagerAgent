package com.example.filemanageragent.ui.feature.agent

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.filemanageragent.data.remote.AgentAction
import com.example.filemanageragent.data.remote.AgentPlanDto
import com.example.filemanageragent.data.remote.AgentResponseDto
import com.example.filemanageragent.data.remote.AgentResponseMode
import com.example.filemanageragent.data.remote.ApiException
import com.example.filemanageragent.data.remote.AttachmentDto
import com.example.filemanageragent.data.remote.AttachmentParseStatus
import com.example.filemanageragent.data.remote.ConversationDto
import com.example.filemanageragent.data.remote.ConversationStatus
import com.example.filemanageragent.data.remote.FileQueryPlanRequest
import com.example.filemanageragent.data.remote.MessageRole
import com.example.filemanageragent.data.remote.MessageStatus
import com.example.filemanageragent.data.remote.MessageDto
import com.example.filemanageragent.data.remote.PlanDecision
import com.example.filemanageragent.data.remote.PlanExecutionStatus
import com.example.filemanageragent.data.remote.PlanResultItemDto
import com.example.filemanageragent.data.remote.PlanResultRequest
import com.example.filemanageragent.data.remote.PrincipalType
import com.example.filemanageragent.data.remote.toLocalFileQueryOrNull
import com.example.filemanageragent.data.remote.toLocalActivityQueryOrNull
import com.example.filemanageragent.data.preferences.AppPreferencesStore
import com.example.filemanageragent.data.repository.AgentRepository
import com.example.filemanageragent.data.repository.AgentMessageFileRepository
import com.example.filemanageragent.data.repository.AttachmentRepository
import com.example.filemanageragent.data.repository.AuthRepository
import com.example.filemanageragent.data.repository.ConversationRepository
import com.example.filemanageragent.data.repository.FileRepository
import com.example.filemanageragent.data.security.SecureApiKeyStore
import com.example.filemanageragent.domain.model.IndexedFile
import com.example.filemanageragent.domain.model.FileActivity
import java.time.Instant
import java.time.ZoneId
import java.util.Locale
import java.util.UUID
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

data class AgentChatEntry(
    val id: String,
    val content: String,
    val isUser: Boolean,
    val action: AgentChatAction? = null,
    val attachments: List<AttachmentDto> = emptyList(),
    val relatedFiles: List<IndexedFile> = emptyList(),
)

enum class AgentChatAction {
    CONFIGURE_API_KEY,
}

private data class AgentRequestResult(
    val conversationId: String,
    val candidates: List<IndexedFile>,
    val requestedLocalFiles: Boolean,
    val mutatingOperationRequested: Boolean,
    val response: AgentResponseDto,
)

private data class ActivityCandidateSelection(
    val activities: List<FileActivity>,
    val files: List<IndexedFile>,
    val queryPlanId: String,
)

private data class CandidateSelection(
    val files: List<IndexedFile>,
    val queryPlanId: String? = null,
) {
    companion object {
        val Empty = CandidateSelection(emptyList())
    }
}

private data class ConversationHistorySnapshot(
    val messages: List<MessageDto>,
    val relatedFilesByMessage: Map<String, List<IndexedFile>>,
)

data class AgentUiState(
    val command: String = "",
    val results: List<IndexedFile> = emptyList(),
    val messages: List<AgentChatEntry> = emptyList(),
    val attachments: List<AttachmentDto> = emptyList(),
    val pendingPlan: AgentPlanDto? = null,
    val conversationId: String? = null,
    val conversationTitle: String = "新会话",
    val isConversationReadOnly: Boolean = false,
    val conversations: List<ConversationDto> = emptyList(),
    val hasSearched: Boolean = false,
    val isLoading: Boolean = false,
    val isUploading: Boolean = false,
    val isProcessingPlan: Boolean = false,
    val isCreatingConversation: Boolean = false,
    val isLoadingHistory: Boolean = false,
    val conversationActionId: String? = null,
    val isConversationHistoryVisible: Boolean = false,
    val historyError: String? = null,
    val error: String? = null,
)

class AgentViewModel(
    private val fileRepository: FileRepository,
    private val authRepository: AuthRepository,
    private val conversationRepository: ConversationRepository,
    private val attachmentRepository: AttachmentRepository,
    private val agentRepository: AgentRepository,
    private val agentMessageFileRepository: AgentMessageFileRepository,
    private val apiKeyStore: SecureApiKeyStore,
    private val preferencesStore: AppPreferencesStore,
) : ViewModel() {
    private val _uiState = MutableStateFlow(AgentUiState())
    val uiState: StateFlow<AgentUiState> = _uiState.asStateFlow()
    private val executionIdsByPlanId = mutableMapOf<String, String>()
    private val confirmedPlanIds = mutableSetOf<String>()

    fun updateCommand(value: String) = _uiState.update { it.copy(command = value, error = null) }

    fun search() = viewModelScope.launch {
        val query = uiState.value.command.trim()
        if (query.isEmpty() || uiState.value.isLoading) return@launch
        if (uiState.value.isConversationReadOnly) {
            _uiState.update {
                it.copy(
                    messages = it.messages + AgentChatEntry(
                        id = "archived-conversation-${System.nanoTime()}",
                        content = "这条历史会话已经归档，无法继续发送。请新建会话后再告诉我你的需求。",
                        isUser = false,
                    ),
                )
            }
            return@launch
        }
        val requestedActivities = LocalActivityIntentDetector.shouldQueryActivities(query)
        val requestedLocalFiles =
            requestedActivities || LocalFileIntentDetector.shouldProvideCandidates(query)
        val mutatingOperationRequested = LocalFileIntentDetector.isMutatingOperation(query)
        val previousResults = uiState.value.results
        val sentAttachments = uiState.value.attachments
        val attachmentIds = sentAttachments.map { it.attachmentId }
        val pendingUserMessageId = "local-${System.nanoTime()}"
        _uiState.update {
            it.copy(
                command = "",
                isLoading = true,
                hasSearched = requestedLocalFiles,
                error = null,
                messages = it.messages + AgentChatEntry(
                    id = pendingUserMessageId,
                    content = query,
                    isUser = true,
                    attachments = sentAttachments,
                ),
            )
        }

        val result = runCatching {
            val session = authRepository.ensureSession().getOrThrow()
            val apiKey = if (session.principalType == PrincipalType.GUEST) {
                apiKeyStore.load()?.takeIf(String::isNotBlank)
                    ?: throw AgentConversationException(
                        message = "你还没有配置 DeepSeek API Key。配置后，我才能帮你分析和整理文件。",
                        action = AgentChatAction.CONFIGURE_API_KEY,
                    )
            } else {
                null
            }
            val conversationId = ensureConversation()
            val activitySelection = if (requestedActivities) {
                findActivityCandidates(query, apiKey)
            } else {
                null
            }
            val ordinalReference = if (requestedActivities) {
                null
            } else {
                LocalFileIntentDetector.previousFileReference(query)
            }
            val ordinalFile = ordinalReference?.let { reference ->
                if (previousResults.isEmpty()) {
                    throw AgentConversationException(
                        "当前会话中还没有可按序号选择的文件，请先让我查找文件。",
                    )
                }
                val index = reference.zeroBasedIndex(previousResults.size)
                val ordinalLabel = if (reference.fromEnd) {
                    "倒数第 ${reference.position} 个"
                } else {
                    "第 ${reference.position} 个"
                }
                previousResults.getOrNull(index)
                    ?: throw AgentConversationException(
                        "上一轮只找到 ${previousResults.size} 个文件，无法选择$ordinalLabel。",
                    )
            }
            val reusesPreviousFiles = previousResults.isNotEmpty() &&
                (
                    LocalFileIntentDetector.referencesPreviousFiles(query) ||
                        previousResults.size == 1 &&
                        LocalFileIntentDetector.isImplicitSingleFileContinuation(query)
                )
            val candidateSelection = when {
                activitySelection != null -> CandidateSelection(activitySelection.files)
                !requestedLocalFiles -> CandidateSelection.Empty
                ordinalFile != null -> CandidateSelection(listOf(ordinalFile))
                reusesPreviousFiles -> CandidateSelection(previousResults)
                else -> findCandidateFiles(query, apiKey)
            }
            val candidates = candidateSelection.files
            if (requestedActivities && activitySelection?.activities.isNullOrEmpty()) {
                throw AgentConversationException(
                    "当前时间线中没有找到符合条件的活动记录。你可以换一个时间范围或活动类型再试。",
                )
            }
            val agentPreferences = preferencesStore.state.value
            val response = agentRepository.sendMessage(
                conversationId = conversationId,
                content = query,
                candidates = candidates,
                activityCandidates = activitySelection?.activities.orEmpty(),
                attachmentIds = attachmentIds,
                deepSeekApiKey = apiKey,
                responseMode = if (
                    requestedLocalFiles &&
                    (!requestedActivities || mutatingOperationRequested)
                ) {
                    AgentResponseMode.ANSWER_AND_PLAN
                } else {
                    AgentResponseMode.ANSWER_ONLY
                },
                queryPlanId = candidateSelection.queryPlanId,
                activityQueryPlanId = activitySelection?.queryPlanId,
                assistantTone = agentPreferences.agentTone,
                customToneInstruction = agentPreferences.customAgentToneInstruction,
            ).getOrThrow()
            AgentRequestResult(
                conversationId = conversationId,
                candidates = candidates,
                requestedLocalFiles = requestedLocalFiles,
                mutatingOperationRequested = mutatingOperationRequested,
                response = response,
            )
        }

        result.mapCatching { requestResult ->
            val conversationId = requestResult.conversationId
            val candidates = requestResult.candidates
            val response = requestResult.response
            val plan = response.plan ?: response.assistantMessage.plan
            val cloudFileUids = (
                response.assistantMessage.relatedFiles.orEmpty().map { it.fileUid } +
                    plan?.affectedFiles.orEmpty().map { it.fileUid }
                ).distinct()
            val cloudFiles = fileRepository.findFilesByUids(cloudFileUids)
            val candidatePool = (candidates + cloudFiles).distinctBy(IndexedFile::fileUid)
            val affectedIds = plan?.affectedFileIds.orEmpty().toSet()
            val affectedUids = plan?.affectedFiles.orEmpty().map { it.fileUid }.toSet()
            val visibleResults = when {
                // An operation plan is authoritative: only show files that the
                // backend explicitly selected for the requested action.
                affectedUids.isNotEmpty() ->
                    candidatePool.filter { it.fileUid in affectedUids }
                affectedIds.isNotEmpty() -> candidatePool.filter { it.id in affectedIds }
                cloudFiles.isNotEmpty() -> cloudFiles

                // A search answer may legitimately contain no operation plan.
                // In that case the locally matched files sent with this request
                // are the concrete results represented by the assistant text.
                requestResult.requestedLocalFiles &&
                    !requestResult.mutatingOperationRequested -> candidatePool

                // Ordinary conversation must never expose unrelated local files.
                else -> emptyList()
            }
            if (visibleResults.isNotEmpty()) {
                runCatching {
                    agentMessageFileRepository.replaceMessageFiles(
                        conversationId = conversationId,
                        messageId = response.assistantMessage.id,
                        fileIds = visibleResults.map(IndexedFile::id),
                    )
                }
            }
            updateConversationTitleFrom(query)
            _uiState.update {
                it.copy(
                    conversationId = conversationId,
                    messages = it.messages
                        .map { message ->
                            if (message.id == pendingUserMessageId) {
                                message.copy(id = response.userMessageId)
                            } else {
                                message
                            }
                        }
                        .plus(
                            AgentChatEntry(
                                id = response.assistantMessage.id,
                                content = response.assistantMessage.content,
                                isUser = false,
                                relatedFiles = visibleResults,
                            )
                        ),
                    results = if (visibleResults.isNotEmpty()) visibleResults else it.results,
                    attachments = emptyList(),
                    pendingPlan = plan,
                    hasSearched = requestResult.requestedLocalFiles,
                    isLoading = false,
                )
            }
            if (plan != null && !plan.requiresConfirmation) {
                _uiState.update { it.copy(isProcessingPlan = true) }
                startAndExecutePlan(plan)
            }
        }.onFailure { error ->
            val notice = error.toAssistantNotice()
            _uiState.update {
                it.copy(
                    isLoading = false,
                    isProcessingPlan = false,
                    hasSearched = requestedLocalFiles,
                    messages = it.messages + AgentChatEntry(
                        id = "assistant-notice-${System.nanoTime()}",
                        content = notice.message,
                        isUser = false,
                        action = notice.action,
                    ),
                )
            }
        }
    }

    fun openConversationHistory() {
        if (uiState.value.isLoading ||
            uiState.value.isUploading ||
            uiState.value.isProcessingPlan
        ) {
            return
        }
        _uiState.update {
            it.copy(
                isConversationHistoryVisible = true,
                historyError = null,
            )
        }
        refreshConversationHistory()
    }

    fun closeConversationHistory() {
        _uiState.update { it.copy(isConversationHistoryVisible = false, historyError = null) }
    }

    fun refreshConversationHistory() = viewModelScope.launch {
        if (uiState.value.isLoadingHistory || uiState.value.conversationActionId != null) {
            return@launch
        }
        _uiState.update { it.copy(isLoadingHistory = true, historyError = null) }
        runCatching {
            authRepository.ensureSession().getOrThrow()
            conversationRepository.listConversations(limit = 50).getOrThrow().items
        }.onSuccess { conversations ->
            _uiState.update {
                it.copy(
                    conversations = conversations,
                    isLoadingHistory = false,
                )
            }
        }.onFailure { error ->
            _uiState.update {
                it.copy(
                    isLoadingHistory = false,
                    historyError = error.toHistoryMessage(),
                )
            }
        }
    }

    fun createNewConversation() = viewModelScope.launch {
        if (uiState.value.isCreatingConversation ||
            uiState.value.isLoading ||
            uiState.value.isUploading ||
            uiState.value.isProcessingPlan ||
            uiState.value.conversationActionId != null
        ) {
            return@launch
        }
        _uiState.update {
            it.copy(
                isCreatingConversation = true,
                historyError = null,
                error = null,
            )
        }
        runCatching {
            authRepository.ensureSession().getOrThrow()
            conversationRepository.createConversation(title = null).getOrThrow()
        }.onSuccess { conversation ->
            _uiState.update {
                it.copy(
                    conversationId = conversation.id,
                    conversationTitle = conversation.displayTitle(),
                    isConversationReadOnly = false,
                    conversations = listOf(conversation) + it.conversations.filterNot { item ->
                        item.id == conversation.id
                    },
                    command = "",
                    messages = emptyList(),
                    results = emptyList(),
                    attachments = emptyList(),
                    pendingPlan = null,
                    hasSearched = false,
                    isCreatingConversation = false,
                    isConversationHistoryVisible = false,
                )
            }
        }.onFailure { error ->
            _uiState.update {
                it.copy(
                    isCreatingConversation = false,
                    historyError = error.toHistoryMessage("暂时无法新建会话"),
                    messages = it.messages + AgentChatEntry(
                        id = "new-conversation-error-${System.nanoTime()}",
                        content = "暂时无法新建会话，请检查网络后重试。",
                        isUser = false,
                    ),
                )
            }
        }
    }

    fun selectConversation(conversation: ConversationDto) = viewModelScope.launch {
        if (uiState.value.isLoadingHistory ||
            uiState.value.isLoading ||
            uiState.value.isUploading ||
            uiState.value.isProcessingPlan ||
            uiState.value.conversationActionId != null
        ) {
            return@launch
        }
        val selectingCurrentConversation = conversation.id == uiState.value.conversationId
        _uiState.update { it.copy(isLoadingHistory = true, historyError = null) }
        runCatching {
            authRepository.ensureSession().getOrThrow()
            persistCurrentMessageFiles()
            val remoteMessages = conversationRepository.listMessages(
                conversationId = conversation.id,
                limit = 100,
            ).getOrThrow().items
            val storedFileIds = runCatching {
                agentMessageFileRepository.findConversationFiles(conversation.id)
            }.getOrDefault(emptyMap())
            val persistedOrPlannedFileIds = remoteMessages.associate { message ->
                val relatedIds = storedFileIds[message.id]
                    .orEmpty()
                    .plus(message.plan?.affectedFileIds.orEmpty())
                    .distinct()
                message.id to relatedIds
            }
            val relatedFileIdsByMessage = recoverLegacyHistoryFileIds(
                conversationId = conversation.id,
                messages = remoteMessages,
                existingFileIdsByMessage = persistedOrPlannedFileIds,
            )
            val indexedFiles = runCatching {
                fileRepository.findFilesByIds(
                    relatedFileIdsByMessage.values.flatten().distinct()
                )
            }.getOrDefault(emptyList())
            val filesById = indexedFiles.associateBy(IndexedFile::id)
            val cloudUidsByMessage = remoteMessages.associate { message ->
                message.id to (
                    message.relatedFiles.orEmpty().map { it.fileUid } +
                        message.plan?.affectedFiles.orEmpty().map { it.fileUid }
                    ).distinct()
            }
            val cloudFilesByUid = runCatching {
                fileRepository.findFilesByUids(cloudUidsByMessage.values.flatten().distinct())
            }.getOrDefault(emptyList()).associateBy(IndexedFile::fileUid)
            val relatedFilesByMessage = remoteMessages.associate { message ->
                val localFiles = relatedFileIdsByMessage[message.id]
                    .orEmpty()
                    .mapNotNull(filesById::get)
                val cloudFiles = cloudUidsByMessage[message.id]
                    .orEmpty()
                    .mapNotNull(cloudFilesByUid::get)
                message.id to (localFiles + cloudFiles).distinctBy(IndexedFile::fileUid)
            }
            ConversationHistorySnapshot(
                messages = remoteMessages,
                relatedFilesByMessage = relatedFilesByMessage,
            )
        }.onSuccess { history ->
            val chatMessages = history.messages
                .asReversed()
                .filter { message ->
                    message.status != MessageStatus.CANCELLED &&
                        message.content.isNotBlank() &&
                        message.role in setOf(MessageRole.USER, MessageRole.ASSISTANT)
                }
                .map { message ->
                    AgentChatEntry(
                        id = message.id,
                        content = message.content,
                        isUser = message.role == MessageRole.USER,
                        attachments = message.attachments.orEmpty(),
                        relatedFiles = history.relatedFilesByMessage[message.id].orEmpty(),
                    )
                }
            val restoredMessagesById = chatMessages.associateBy(AgentChatEntry::id)
            _uiState.update { state ->
                val resolvedMessages = if (selectingCurrentConversation &&
                    state.messages.isNotEmpty()
                ) {
                    state.messages.map { currentMessage ->
                        val restoredMessage = restoredMessagesById[currentMessage.id]
                        if (restoredMessage != null) {
                            currentMessage.copy(
                                attachments = restoredMessage.attachments
                                    .ifEmpty { currentMessage.attachments },
                                relatedFiles = restoredMessage.relatedFiles
                                    .ifEmpty { currentMessage.relatedFiles },
                            )
                        } else {
                            currentMessage
                        }
                    }
                } else {
                    chatMessages
                }
                val latestRelatedFiles = resolvedMessages
                    .asReversed()
                    .firstOrNull { it.relatedFiles.isNotEmpty() }
                    ?.relatedFiles
                    .orEmpty()
                state.copy(
                    conversationId = conversation.id,
                    conversationTitle = conversation.displayTitle(),
                    isConversationReadOnly = conversation.status == ConversationStatus.ARCHIVED,
                    messages = resolvedMessages,
                    results = latestRelatedFiles,
                    attachments = if (selectingCurrentConversation) {
                        state.attachments
                    } else {
                        emptyList()
                    },
                    pendingPlan = if (selectingCurrentConversation) {
                        state.pendingPlan
                    } else {
                        null
                    },
                    hasSearched = resolvedMessages.isNotEmpty(),
                    isLoadingHistory = false,
                    isConversationHistoryVisible = false,
                )
            }
        }.onFailure { error ->
            _uiState.update {
                it.copy(
                    isLoadingHistory = false,
                    historyError = error.toHistoryMessage("无法读取这条会话"),
                )
            }
        }
    }

    fun renameConversation(conversation: ConversationDto, value: String) = viewModelScope.launch {
        val title = value.trim()
        if (title.isEmpty()) {
            _uiState.update { it.copy(historyError = "会话标题不能为空。") }
            return@launch
        }
        if (title.length > 200) {
            _uiState.update { it.copy(historyError = "会话标题不能超过 200 个字符。") }
            return@launch
        }
        if (uiState.value.conversationActionId != null ||
            uiState.value.isLoadingHistory ||
            uiState.value.isLoading ||
            uiState.value.isUploading ||
            uiState.value.isProcessingPlan
        ) {
            return@launch
        }
        if (title == conversation.title?.trim()) return@launch

        _uiState.update {
            it.copy(
                conversationActionId = conversation.id,
                historyError = null,
            )
        }
        runCatching {
            authRepository.ensureSession().getOrThrow()
            conversationRepository.updateConversation(
                conversationId = conversation.id,
                title = title,
            ).getOrThrow()
        }.onSuccess {
            _uiState.update { state ->
                state.copy(
                    conversationActionId = null,
                    conversationTitle = if (state.conversationId == conversation.id) {
                        title
                    } else {
                        state.conversationTitle
                    },
                    conversations = state.conversations.map { item ->
                        if (item.id == conversation.id) item.copy(title = title) else item
                    },
                )
            }
        }.onFailure { error ->
            _uiState.update {
                it.copy(
                    conversationActionId = null,
                    historyError = error.toHistoryMessage("无法修改会话标题"),
                )
            }
        }
    }

    fun deleteConversation(conversation: ConversationDto) = viewModelScope.launch {
        if (uiState.value.conversationActionId != null ||
            uiState.value.isLoadingHistory ||
            uiState.value.isLoading ||
            uiState.value.isUploading ||
            uiState.value.isProcessingPlan
        ) {
            return@launch
        }

        _uiState.update {
            it.copy(
                conversationActionId = conversation.id,
                historyError = null,
            )
        }
        runCatching {
            authRepository.ensureSession().getOrThrow()
            conversationRepository.deleteConversation(conversation.id).getOrThrow()
        }.onSuccess {
            runCatching {
                agentMessageFileRepository.clearConversation(conversation.id)
            }
            _uiState.update { state ->
                val deletingCurrent = state.conversationId == conversation.id
                state.copy(
                    conversationActionId = null,
                    conversations = state.conversations.filterNot { item ->
                        item.id == conversation.id
                    },
                    conversationId = if (deletingCurrent) null else state.conversationId,
                    conversationTitle = if (deletingCurrent) "新会话" else state.conversationTitle,
                    isConversationReadOnly = if (deletingCurrent) false else state.isConversationReadOnly,
                    command = if (deletingCurrent) "" else state.command,
                    messages = if (deletingCurrent) emptyList() else state.messages,
                    results = if (deletingCurrent) emptyList() else state.results,
                    attachments = if (deletingCurrent) emptyList() else state.attachments,
                    pendingPlan = if (deletingCurrent) null else state.pendingPlan,
                    hasSearched = if (deletingCurrent) false else state.hasSearched,
                )
            }
        }.onFailure { error ->
            _uiState.update {
                it.copy(
                    conversationActionId = null,
                    historyError = error.toHistoryMessage("无法删除会话"),
                )
            }
        }
    }

    fun uploadAttachment(uri: Uri) = viewModelScope.launch {
        if (uiState.value.isUploading) return@launch
        if (uiState.value.attachments.size >= 5) {
            _uiState.update { it.copy(error = "每条消息最多添加 5 个附件") }
            return@launch
        }
        _uiState.update { it.copy(isUploading = true, error = null) }
        runCatching {
            authRepository.ensureSession().getOrThrow()
            val conversationId = ensureConversation()
            val uploaded = attachmentRepository.uploadAttachment(conversationId, uri).getOrThrow()
            conversationId to awaitAttachmentReady(uploaded)
        }.onSuccess { (conversationId, attachment) ->
            _uiState.update {
                it.copy(
                    conversationId = conversationId,
                    attachments = (it.attachments + attachment).take(5),
                    isUploading = false,
                )
            }
        }.onFailure { error ->
            _uiState.update {
                it.copy(
                    isUploading = false,
                    error = error.toAttachmentUploadMessage(),
                )
            }
        }
    }

    fun removeAttachment(attachmentId: String) = viewModelScope.launch {
        val original = uiState.value.attachments
        _uiState.update { it.copy(attachments = it.attachments.filterNot { item -> item.attachmentId == attachmentId }) }
        attachmentRepository.deleteAttachment(attachmentId)
            .onFailure { error ->
                _uiState.update {
                    it.copy(
                        attachments = original,
                        error = error.message ?: "删除附件失败",
                    )
                }
            }
    }

    fun decidePlan(
        confirmed: Boolean,
        moveTargetTreeUri: String? = null,
    ) = viewModelScope.launch {
        val plan = uiState.value.pendingPlan ?: return@launch
        if (uiState.value.isProcessingPlan) return@launch
        // MOVE 的真实目录只能来自 Android 系统目录选择器，绝不读取模型参数。
        if (confirmed && plan.action == AgentAction.MOVE && moveTargetTreeUri.isNullOrBlank()) {
            _uiState.update { it.copy(error = "请先选择文件要移动到的目标目录") }
            return@launch
        }
        _uiState.update { it.copy(isProcessingPlan = true, error = null) }
        val decision = if (confirmed) PlanDecision.CONFIRMED else PlanDecision.REJECTED
        if (confirmed && plan.planId in confirmedPlanIds) {
            startAndExecutePlan(plan, moveTargetTreeUri)
            return@launch
        }
        agentRepository.decidePlan(plan.planId, decision)
            .onSuccess {
                if (confirmed) {
                    confirmedPlanIds += plan.planId
                    startAndExecutePlan(plan, moveTargetTreeUri)
                } else {
                    executionIdsByPlanId.remove(plan.planId)
                    confirmedPlanIds.remove(plan.planId)
                    _uiState.update {
                        it.copy(
                            pendingPlan = null,
                            isProcessingPlan = false,
                            messages = it.messages + AgentChatEntry(
                                id = "plan-rejected-${System.nanoTime()}",
                                content = "好的，已取消这次文件操作。",
                                isUser = false,
                            ),
                        )
                    }
                }
            }
            .onFailure { error ->
                val apiError = error as? ApiException
                if (confirmed && apiError?.apiCode == "PLAN_ALREADY_DECIDED") {
                    // 确认响应可能在网络中丢失；继续用同一执行 ID 认领，由后端状态决定能否执行。
                    confirmedPlanIds += plan.planId
                    startAndExecutePlan(plan, moveTargetTreeUri)
                } else {
                    _uiState.update {
                        it.copy(
                            isProcessingPlan = false,
                            messages = it.messages + AgentChatEntry(
                                id = "plan-decision-error-${System.nanoTime()}",
                                content = "这次操作确认没有提交成功，请稍后再试。",
                                isUser = false,
                            ),
                        )
                    }
                }
            }
    }

    fun onMoveTargetSelectionCancelled() {
        _uiState.update { it.copy(error = "已取消选择目标目录，移动计划尚未执行") }
    }

    fun toggleFavorite(id: Long) = viewModelScope.launch {
        fileRepository.toggleFavorite(id)
        _uiState.update { state ->
            state.copy(
                results = state.results.map { file ->
                    if (file.id == id) file.copy(isFavorite = !file.isFavorite) else file
                },
                messages = state.messages.map { message ->
                    message.copy(
                        relatedFiles = message.relatedFiles.map { file ->
                            if (file.id == id) {
                                file.copy(isFavorite = !file.isFavorite)
                            } else {
                                file
                            }
                        },
                    )
                },
            )
        }
    }

    fun recordOpened(id: Long) = viewModelScope.launch { fileRepository.recordFileOpened(id) }

    private suspend fun ensureConversation(): String {
        uiState.value.conversationId?.let { return it }
        val conversation = conversationRepository.createConversation(
            title = null,
        ).getOrThrow()
        _uiState.update {
            it.copy(
                conversationId = conversation.id,
                conversationTitle = conversation.displayTitle(),
                isConversationReadOnly = false,
            )
        }
        return conversation.id
    }

    private suspend fun persistCurrentMessageFiles() {
        val state = uiState.value
        val conversationId = state.conversationId ?: return
        state.messages
            .asSequence()
            .filter { it.relatedFiles.isNotEmpty() }
            .forEach { message ->
                runCatching {
                    agentMessageFileRepository.replaceMessageFiles(
                        conversationId = conversationId,
                        messageId = message.id,
                        fileIds = message.relatedFiles.map(IndexedFile::id),
                    )
                }
            }
    }

    private suspend fun recoverLegacyHistoryFileIds(
        conversationId: String,
        messages: List<MessageDto>,
        existingFileIdsByMessage: Map<String, List<Long>>,
    ): Map<String, List<Long>> {
        val resolved = existingFileIdsByMessage.toMutableMap()
        var pendingUserMessage: MessageDto? = null

        messages.asReversed().forEach { message ->
            when (message.role) {
                MessageRole.USER -> pendingUserMessage = message
                MessageRole.ASSISTANT -> {
                    val userMessage = pendingUserMessage
                    pendingUserMessage = null
                    if (userMessage == null ||
                        resolved[message.id].orEmpty().isNotEmpty() ||
                        !LocalFileIntentDetector.shouldProvideCandidates(userMessage.content) ||
                        LocalFileIntentDetector.isMutatingOperation(userMessage.content)
                    ) {
                        return@forEach
                    }

                    val recoveredFiles = findHistoricalCandidateFiles(userMessage)
                    if (recoveredFiles.isNotEmpty()) {
                        val recoveredIds = recoveredFiles.map(IndexedFile::id)
                        resolved[message.id] = recoveredIds
                        runCatching {
                            agentMessageFileRepository.replaceMessageFiles(
                                conversationId = conversationId,
                                messageId = message.id,
                                fileIds = recoveredIds,
                            )
                        }
                    }
                }
                else -> Unit
            }
        }
        return resolved
    }

    private suspend fun findHistoricalCandidateFiles(
        userMessage: MessageDto,
    ): List<IndexedFile> {
        val messageTimeMillis = runCatching {
            Instant.parse(userMessage.createdAt).toEpochMilli()
        }.getOrDefault(System.currentTimeMillis())
        val parsedQuery = LocalFileQueryParser.parse(
            input = userMessage.content,
            nowMillis = messageTimeMillis,
            zoneId = ZoneId.systemDefault(),
        )
        parsedQuery?.let { parsed ->
            val queriedFiles = fileRepository.queryFiles(parsed.query)
                .distinctBy(IndexedFile::id)
                .take(MAX_CANDIDATE_FILES)
            if (queriedFiles.isNotEmpty()) {
                return queriedFiles
            }
        }

        val keyword = LocalFileIntentDetector.extractSearchKeyword(userMessage.content)
        return if (keyword.isBlank()) {
            emptyList()
        } else {
            fileRepository.search(keyword)
                .distinctBy(IndexedFile::id)
                .take(MAX_CANDIDATE_FILES)
        }
    }

    private fun updateConversationTitleFrom(query: String) {
        val state = uiState.value
        val conversationId = state.conversationId ?: return
        if (state.conversationTitle != "新会话") return
        val title = query
            .replace(Regex("\\s+"), " ")
            .trim()
            .take(24)
            .ifBlank { "新会话" }
        _uiState.update { it.copy(conversationTitle = title) }
        viewModelScope.launch {
            conversationRepository.updateConversation(conversationId, title = title)
                .onFailure {
                    _uiState.update { current ->
                        if (current.conversationId == conversationId &&
                            current.conversationTitle == title
                        ) {
                            current.copy(conversationTitle = "新会话")
                        } else {
                            current
                        }
                    }
                }
        }
    }

    private suspend fun findCandidateFiles(
        command: String,
        deepSeekApiKey: String?,
    ): CandidateSelection {
        val localParsedQuery = LocalFileQueryParser.parse(command)
        val remoteQuery = withTimeoutOrNull(FILE_QUERY_PLANNER_TIMEOUT_MILLIS) {
            agentRepository.createFileQueryPlan(
                request = FileQueryPlanRequest(
                    clientRequestId = UUID.randomUUID().toString(),
                    content = command,
                    locale = Locale.getDefault().toLanguageTag(),
                    timezone = ZoneId.systemDefault().id,
                    clientNow = Instant.now().toString(),
                ),
                deepSeekApiKey = deepSeekApiKey,
            ).getOrNull()?.toLocalFileQueryOrNull()
        }

        remoteQuery?.let { query ->
            val remoteFiles = fileRepository.queryFiles(query)
                .distinctBy { it.id }
                .take(MAX_CANDIDATE_FILES)
            if (remoteFiles.isNotEmpty()) {
                return CandidateSelection(
                    files = remoteFiles,
                    queryPlanId = query.queryPlanId,
                )
            }
        }

        localParsedQuery?.let { parsed ->
            val localFiles = fileRepository.queryFiles(parsed.query)
                .distinctBy { it.id }
                .take(MAX_CANDIDATE_FILES)
            if (localFiles.isNotEmpty()) {
                // The remote plan returned no candidates (or timed out), so do
                // not attach its ID to a different locally normalized query.
                return CandidateSelection(files = localFiles)
            }
        }

        val keyword = LocalFileIntentDetector.extractSearchKeyword(command)
        val fallbackFiles = if (keyword.isBlank()) {
            emptyList()
        } else {
            fileRepository.search(keyword)
                .distinctBy { it.id }
                .take(MAX_CANDIDATE_FILES)
        }
        return CandidateSelection(files = fallbackFiles)
    }

    private suspend fun findActivityCandidates(
        command: String,
        deepSeekApiKey: String?,
    ): ActivityCandidateSelection {
        val query = withTimeoutOrNull(FILE_QUERY_PLANNER_TIMEOUT_MILLIS) {
            agentRepository.createActivityQueryPlan(
                request = FileQueryPlanRequest(
                    clientRequestId = UUID.randomUUID().toString(),
                    content = command,
                    locale = Locale.getDefault().toLanguageTag(),
                    timezone = ZoneId.systemDefault().id,
                    clientNow = Instant.now().toString(),
                ),
                deepSeekApiKey = deepSeekApiKey,
            ).getOrNull()?.toLocalActivityQueryOrNull()
        } ?: throw AgentConversationException(
            "暂时无法理解这条时间线查询，请稍后重试或明确说明时间、操作类型和文件类型。",
        )

        val activities = fileRepository.queryActivities(query)
            .distinctBy(FileActivity::id)
            .take(MAX_CANDIDATE_FILES)
        val fileIds = activities.mapNotNull(FileActivity::fileId).distinct()
        val filesById = fileRepository.findFilesByIds(fileIds).associateBy(IndexedFile::id)
        val files = fileIds.mapNotNull(filesById::get)

        return ActivityCandidateSelection(
            activities = activities,
            files = files,
            queryPlanId = query.activityQueryPlanId,
        )
    }

    private suspend fun awaitAttachmentReady(initial: AttachmentDto): AttachmentDto {
        var attachment = initial
        repeat(30) {
            when (attachment.parseStatus) {
                AttachmentParseStatus.READY,
                AttachmentParseStatus.TRUNCATED -> return attachment
                AttachmentParseStatus.UNSUPPORTED ->
                    error("后端暂不支持解析文件：${attachment.fileName}")
                AttachmentParseStatus.FAILED ->
                    error("文件解析失败：${attachment.errorCode ?: attachment.fileName}")
                AttachmentParseStatus.DELETED ->
                    error("附件已被删除")
                AttachmentParseStatus.QUEUED,
                AttachmentParseStatus.PARSING -> {
                    delay(1_000)
                    attachment = attachmentRepository.getAttachment(attachment.attachmentId).getOrThrow()
                }
            }
        }
        error("文件解析超时，请稍后重新选择")
    }

    private suspend fun executeAndReport(
        plan: AgentPlanDto,
        moveTargetTreeUri: String? = null,
    ) {
        val targets = resolvePlanTargets(plan)
        val executedItems = when (plan.action) {
            AgentAction.ADD_TO_VIRTUAL_CATEGORY,
            AgentAction.REMOVE_FROM_VIRTUAL_CATEGORY ->
                executeCategoryPlan(plan, targets.resolved.map(ResolvedPlanTarget::fileId))
            else -> targets.resolved.map { target ->
                executePlanItem(plan, target, moveTargetTreeUri)
            }
        }
        val items = executedItems + targets.missing
        val successfullyRemovedIds = if (plan.action == AgentAction.MOVE_TO_TRASH) {
            items.filter(PlanResultItemDto::success).map(PlanResultItemDto::localFileId).toSet()
        } else {
            emptySet()
        }
        val successfullyFavoriteStates = if (plan.action == AgentAction.TOGGLE_FAVORITE) {
            val favorite = plan.parameters["favorite"]?.asBoolean
            if (favorite == null) {
                emptyMap()
            } else {
                items
                    .filter(PlanResultItemDto::success)
                    .associate { it.localFileId to favorite }
            }
        } else {
            emptyMap()
        }
        val successfullyRenamedFiles = if (plan.action == AgentAction.RENAME) {
            val requestedName = plan.parameters["newName"]?.asString.orEmpty()
            items
                .filter(PlanResultItemDto::success)
                .associate { item ->
                    item.localFileId to resolveAgentRenameName(
                        requestedName = requestedName,
                        originalName = findContextFile(item.localFileId)?.displayName,
                    )
                }
        } else {
            emptyMap()
        }
        val status = when {
            items.all { it.success } -> PlanExecutionStatus.SUCCEEDED
            items.none { it.success } -> PlanExecutionStatus.FAILED
            else -> PlanExecutionStatus.PARTIAL_SUCCESS
        }
        val completionMessage = buildPlanCompletionMessage(plan, status, items)
        agentRepository.reportPlanResult(
            plan.planId,
            PlanResultRequest(
                status = status,
                items = items,
                completedAt = Instant.now().toString(),
            ),
        ).onSuccess {
            executionIdsByPlanId.remove(plan.planId)
            confirmedPlanIds.remove(plan.planId)
            _uiState.update {
                it.copy(
                    pendingPlan = null,
                    isProcessingPlan = false,
                    results = it.results.applyAgentFileChanges(
                        removedIds = successfullyRemovedIds,
                        renamedFiles = successfullyRenamedFiles,
                        favoriteStates = successfullyFavoriteStates,
                    ),
                    messages = completionMessage?.let { message ->
                        it.messages + AgentChatEntry(
                            id = "plan-${System.nanoTime()}",
                            content = message,
                            isUser = false,
                        )
                    }?.map { chatEntry ->
                        chatEntry.copy(
                            relatedFiles = chatEntry.relatedFiles.applyAgentFileChanges(
                                removedIds = successfullyRemovedIds,
                                renamedFiles = successfullyRenamedFiles,
                                favoriteStates = successfullyFavoriteStates,
                            ),
                        )
                    } ?: it.messages.map { chatEntry ->
                        chatEntry.copy(
                            relatedFiles = chatEntry.relatedFiles.applyAgentFileChanges(
                                removedIds = successfullyRemovedIds,
                                renamedFiles = successfullyRenamedFiles,
                                favoriteStates = successfullyFavoriteStates,
                            ),
                        )
                    },
                )
            }
        }.onFailure {
            executionIdsByPlanId.remove(plan.planId)
            confirmedPlanIds.remove(plan.planId)
            val unsyncedMessage = listOfNotNull(
                completionMessage,
                "执行结果暂时无法同步到会话，请稍后重试。",
            ).joinToString(separator = "\n\n")
            _uiState.update {
                it.copy(
                    pendingPlan = null,
                    isProcessingPlan = false,
                    results = it.results.applyAgentFileChanges(
                        removedIds = successfullyRemovedIds,
                        renamedFiles = successfullyRenamedFiles,
                        favoriteStates = successfullyFavoriteStates,
                    ),
                    messages = (
                        it.messages + AgentChatEntry(
                            id = "plan-result-error-${System.nanoTime()}",
                            content = unsyncedMessage,
                            isUser = false,
                        )
                        ).map { chatEntry ->
                        chatEntry.copy(
                            relatedFiles = chatEntry.relatedFiles.applyAgentFileChanges(
                                removedIds = successfullyRemovedIds,
                                renamedFiles = successfullyRenamedFiles,
                                favoriteStates = successfullyFavoriteStates,
                            ),
                        )
                    },
                )
            }
        }
    }

    /**
     * 在触碰真实文件前先向后端认领执行权。
     *
     * 同一个 planId 在当前 ViewModel 生命周期内始终复用同一 clientExecutionId，
     * 因此确认响应或开始执行响应丢失后可以安全重试，不会被当成另一轮执行。
     */
    private suspend fun startAndExecutePlan(
        plan: AgentPlanDto,
        moveTargetTreeUri: String? = null,
    ) {
        val clientExecutionId = executionIdsByPlanId.getOrPut(plan.planId) {
            UUID.randomUUID().toString()
        }
        agentRepository.startPlanExecution(plan.planId, clientExecutionId)
            .onSuccess { start ->
                if (!start.executionGranted || start.status != "EXECUTING") {
                    _uiState.update {
                        it.copy(
                            isProcessingPlan = false,
                            error = "操作计划尚未获得执行权限，请稍后重试",
                        )
                    }
                    return@onSuccess
                }
                executeAndReport(plan, moveTargetTreeUri)
            }
            .onFailure { error ->
                val apiError = error as? ApiException
                val message = when (apiError?.apiCode) {
                    "PLAN_EXECUTION_CLAIMED" ->
                        "这项操作已在另一个执行会话中启动，为避免重复修改文件，本次不会再次执行。"
                    "PLAN_EXPIRED" ->
                        "操作计划已经过期，请重新发送文件操作请求。"
                    "PLAN_ALREADY_DECIDED" ->
                        "这项操作计划当前已不能再次执行，请重新发送文件操作请求。"
                    else ->
                        "暂时无法开始文件操作，本地文件尚未发生变化，请稍后重试。"
                }
                val terminalFailure = apiError?.apiCode in TERMINAL_PLAN_START_ERRORS
                if (terminalFailure) {
                    executionIdsByPlanId.remove(plan.planId)
                    confirmedPlanIds.remove(plan.planId)
                }
                _uiState.update {
                    it.copy(
                        pendingPlan = if (terminalFailure) null else it.pendingPlan,
                        isProcessingPlan = false,
                        messages = it.messages + AgentChatEntry(
                            id = "plan-start-error-${System.nanoTime()}",
                            content = message,
                            isUser = false,
                        ),
                    )
                }
            }
    }

    /**
     * 虚拟分类是本地元数据操作，一次更新整批文件，避免逐文件写入形成半完成状态。
     */
    private suspend fun executeCategoryPlan(
        plan: AgentPlanDto,
        fileIds: List<Long>,
    ): List<PlanResultItemDto> {
        val assigned = plan.action == AgentAction.ADD_TO_VIRTUAL_CATEGORY
        val result = preferencesStore.createOrAssignCustomCategory(
            categoryId = plan.parameters["categoryId"]?.asString,
            categoryName = plan.parameters["categoryName"]?.asString,
            fileIds = fileIds,
            assigned = assigned,
            createIfMissing = assigned &&
                (plan.parameters["createIfMissing"]?.asBoolean ?: true),
        )
        val failure = result.exceptionOrNull()?.toAgentPlanExecutionError(plan.action)
        return fileIds.map { fileId ->
            PlanResultItemDto(
                localFileId = fileId,
                success = result.isSuccess,
                errorCode = failure?.code?.name,
                message = failure?.userMessage,
            )
        }
    }

    private suspend fun executePlanItem(
        plan: AgentPlanDto,
        target: ResolvedPlanTarget,
        moveTargetTreeUri: String?,
    ): PlanResultItemDto {
        val fileId = target.fileId
        val result = runCatching {
            when (plan.action) {
                AgentAction.SEARCH,
                AgentAction.CLEANUP_SUGGESTION,
                AgentAction.ANSWER_ONLY -> Unit
                AgentAction.MOVE_TO_TRASH -> fileRepository.moveToTrash(fileId).getOrThrow()
                AgentAction.TOGGLE_FAVORITE -> {
                    val favorite = plan.parameters["favorite"]?.asBoolean
                        ?: error("操作计划缺少 favorite")
                    fileRepository.setFavorite(fileId, favorite)
                }
                AgentAction.RENAME -> {
                    val requestedName = plan.parameters["newName"]?.asString
                        ?: error("操作计划缺少 newName")
                    val newName = resolveAgentRenameName(
                        requestedName = requestedName,
                        originalName = findContextFile(fileId)?.displayName,
                    )
                    fileRepository.rename(fileId, newName).getOrThrow()
                }
                AgentAction.MOVE -> {
                    val targetTreeUri = moveTargetTreeUri
                        ?: error("尚未选择目标目录")
                    fileRepository.move(fileId, targetTreeUri).getOrThrow()
                }
                AgentAction.ADD_TO_VIRTUAL_CATEGORY,
                AgentAction.REMOVE_FROM_VIRTUAL_CATEGORY ->
                    error("虚拟分类必须通过批量执行入口处理")
            }
        }
        val failure = result.exceptionOrNull()?.toAgentPlanExecutionError(plan.action)
        return PlanResultItemDto(
            localFileId = fileId,
            deviceId = target.deviceId,
            fileUid = target.fileUid,
            success = result.isSuccess,
            errorCode = failure?.code?.name,
            message = failure?.userMessage,
        )
    }

    /**
     * 将批量执行结果整理为对用户可读的逐文件摘要。
     * 最多展示前五个失败项，避免一次 30 个候选文件让会话消息过长。
     */
    private fun buildPlanCompletionMessage(
        plan: AgentPlanDto,
        status: PlanExecutionStatus,
        items: List<PlanResultItemDto>,
    ): String? {
        if (plan.action in NON_MUTATING_ACTIONS) {
            return null
        }
        val failedItems = items.filterNot(PlanResultItemDto::success)
        if (failedItems.isEmpty()) {
            return "操作已完成，共处理 ${items.size} 个文件。"
        }

        val successCount = items.size - failedItems.size
        val title = when (status) {
            PlanExecutionStatus.PARTIAL_SUCCESS ->
                "操作已完成：成功 $successCount 个，失败 ${failedItems.size} 个。"
            PlanExecutionStatus.FAILED ->
                "操作未完成：${failedItems.size} 个文件处理失败。"
            PlanExecutionStatus.SUCCEEDED ->
                "操作已完成，共处理 ${items.size} 个文件。"
        }
        val details = failedItems
            .take(MAX_VISIBLE_PLAN_FAILURES)
            .joinToString(separator = "\n") { item ->
                val fileName = findContextFile(item.localFileId)?.displayName
                    ?: "文件 ${item.localFileId}"
                "- $fileName：${item.message ?: "操作失败，请稍后重试"}"
            }
        val remaining = failedItems.size - MAX_VISIBLE_PLAN_FAILURES
        val remainingText = if (remaining > 0) {
            "\n- 另有 $remaining 个文件处理失败"
        } else {
            ""
        }
        return "$title\n\n$details$remainingText"
    }

    private suspend fun resolvePlanTargets(plan: AgentPlanDto): ResolvedPlanTargets {
        val affectedFiles = plan.affectedFiles.orEmpty()
        if (affectedFiles.isEmpty()) {
            return ResolvedPlanTargets(
                resolved = plan.affectedFileIds.distinct().map { fileId ->
                    ResolvedPlanTarget(fileId = fileId)
                },
            )
        }
        val filesByUid = fileRepository.findFilesByUids(
            affectedFiles.map { it.fileUid }.distinct()
        ).associateBy(IndexedFile::fileUid)
        val resolved = mutableListOf<ResolvedPlanTarget>()
        val missing = mutableListOf<PlanResultItemDto>()
        affectedFiles.distinctBy { "${it.deviceId}:${it.fileUid}" }.forEach { reference ->
            val local = filesByUid[reference.fileUid]
            if (local == null) {
                missing += PlanResultItemDto(
                    localFileId = reference.localFileIdSnapshot ?: -1L,
                    deviceId = reference.deviceId,
                    fileUid = reference.fileUid,
                    success = false,
                    errorCode = "FILE_NOT_FOUND",
                    message = "该文件已不在当前本地索引中，请重新查询后再操作",
                )
            } else if (
                reference.clientVersion != null &&
                reference.clientVersion != local.syncVersion
            ) {
                missing += PlanResultItemDto(
                    localFileId = local.id,
                    deviceId = reference.deviceId,
                    fileUid = reference.fileUid,
                    success = false,
                    errorCode = "FILE_VERSION_CHANGED",
                    message = "文件在生成操作计划后发生了变化，请重新查询并确认",
                )
            } else {
                resolved += ResolvedPlanTarget(
                    fileId = local.id,
                    deviceId = reference.deviceId,
                    fileUid = reference.fileUid,
                )
            }
        }
        return ResolvedPlanTargets(resolved = resolved, missing = missing)
    }

    private fun findContextFile(fileId: Long): IndexedFile? =
        uiState.value.results.firstOrNull { it.id == fileId }
            ?: uiState.value.messages
                .asReversed()
                .firstNotNullOfOrNull { message ->
                    message.relatedFiles.firstOrNull { it.id == fileId }
                }

    private data class ResolvedPlanTarget(
        val fileId: Long,
        val deviceId: String? = null,
        val fileUid: String? = null,
    )

    private data class ResolvedPlanTargets(
        val resolved: List<ResolvedPlanTarget>,
        val missing: List<PlanResultItemDto> = emptyList(),
    )

    private fun Throwable.toAssistantNotice(): AssistantNotice {
        if (this is AgentConversationException) {
            return AssistantNotice(message = message.orEmpty(), action = action)
        }
        val apiException = this as? ApiException
        return when (apiException?.apiCode) {
            "AI_KEY_REQUIRED" -> AssistantNotice(
                message = "你还没有配置 DeepSeek API Key。配置完成后，再把问题发给我吧。",
                action = AgentChatAction.CONFIGURE_API_KEY,
            )
            "AI_KEY_INVALID" -> AssistantNotice(
                message = "当前 DeepSeek API Key 无法使用，请检查后重新配置。",
                action = AgentChatAction.CONFIGURE_API_KEY,
            )
            "AI_PROVIDER_RATE_LIMITED", "RATE_LIMITED" ->
                AssistantNotice("现在请求有点多，请稍等片刻再试。")
            "AI_PROVIDER_TIMEOUT" ->
                AssistantNotice("这次响应超时了，你可以稍后重新发送。")
            "ATTACHMENT_NOT_READY" ->
                AssistantNotice("附件还在解析中，请稍等片刻后再发送。")
            else -> when {
                apiException?.statusCode == 401 ->
                    AssistantNotice("当前会话已过期，请重新登录后继续使用。")
                (apiException?.statusCode ?: 0) >= 500 ->
                    AssistantNotice("服务暂时不可用，请稍后再试。")
                else -> AssistantNotice("我暂时没能完成这次请求，请检查网络后再试。")
            }
        }
    }

    private fun Throwable.toAttachmentUploadMessage(): String {
        val apiException = this as? ApiException
        return when (apiException?.apiCode) {
            "ATTACHMENT_EMPTY" -> "不能上传空文件，请重新选择。"
            "ATTACHMENT_INVALID_FILENAME" -> "文件名不合法，请修改文件名后重新上传。"
            "ATTACHMENT_TOO_LARGE" -> "附件超过 20 MB，请选择较小的文件。"
            "ATTACHMENT_TYPE_MISMATCH" -> "文件内容与扩展名不一致，请检查文件后重新上传。"
            "ATTACHMENT_TYPE_UNSUPPORTED" ->
                "当前只支持 PDF、Word、Excel、PPT 和常见文本文件。"
            else -> apiException?.message
                ?.takeIf { it.isNotBlank() }
                ?: message?.takeIf { it.isNotBlank() }
                ?: "附件上传失败，请稍后重试。"
        }
    }

    private fun Throwable.toHistoryMessage(prefix: String = "无法读取历史会话"): String =
        "$prefix，请检查网络后重试。"

    companion object {
        private const val FILE_QUERY_PLANNER_TIMEOUT_MILLIS = 8_000L
        private const val MAX_CANDIDATE_FILES = 30
        private const val MAX_VISIBLE_PLAN_FAILURES = 5
        private val NON_MUTATING_ACTIONS = setOf(
            AgentAction.SEARCH,
            AgentAction.CLEANUP_SUGGESTION,
            AgentAction.ANSWER_ONLY,
        )
        private val TERMINAL_PLAN_START_ERRORS = setOf(
            "PLAN_EXECUTION_CLAIMED",
            "PLAN_EXPIRED",
            "PLAN_ALREADY_DECIDED",
        )

        fun factory(
            fileRepository: FileRepository,
            authRepository: AuthRepository,
            conversationRepository: ConversationRepository,
            attachmentRepository: AttachmentRepository,
            agentRepository: AgentRepository,
            agentMessageFileRepository: AgentMessageFileRepository,
            apiKeyStore: SecureApiKeyStore,
            preferencesStore: AppPreferencesStore,
        ) = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T = AgentViewModel(
                fileRepository = fileRepository,
                authRepository = authRepository,
                conversationRepository = conversationRepository,
                attachmentRepository = attachmentRepository,
                agentRepository = agentRepository,
                    agentMessageFileRepository = agentMessageFileRepository,
                    apiKeyStore = apiKeyStore,
                    preferencesStore = preferencesStore,
                ) as T
        }
    }
}

internal fun resolveAgentRenameName(
    requestedName: String,
    originalName: String?,
): String {
    val normalizedName = requestedName
        .trim()
        .trim('"', '\'', '“', '”')
    require(normalizedName.isNotBlank()) { "新文件名不能为空" }

    val originalExtension = originalName
        ?.takeIf { name -> name.lastIndexOf('.') > 0 }
        ?.substringAfterLast('.')
        ?.takeIf(String::isNotBlank)

    return if (originalExtension != null && !normalizedName.hasFileExtension()) {
        "$normalizedName.$originalExtension"
    } else {
        normalizedName
    }
}

private fun String.hasFileExtension(): Boolean {
    val leafName = substringAfterLast('/').substringAfterLast('\\')
    val dotIndex = leafName.lastIndexOf('.')
    return dotIndex in 1 until leafName.lastIndex
}

private fun List<IndexedFile>.applyAgentFileChanges(
    removedIds: Set<Long>,
    renamedFiles: Map<Long, String>,
    favoriteStates: Map<Long, Boolean>,
): List<IndexedFile> = mapNotNull { file ->
    when {
        file.id in removedIds -> null
        file.id in renamedFiles -> file.copy(displayName = renamedFiles.getValue(file.id))
        file.id in favoriteStates -> file.copy(isFavorite = favoriteStates.getValue(file.id))
        else -> file
    }
}

internal fun ConversationDto.displayTitle(): String =
    title?.trim()?.takeIf { it.isNotEmpty() } ?: "新会话"

private data class AssistantNotice(
    val message: String,
    val action: AgentChatAction? = null,
)

private class AgentConversationException(
    override val message: String,
    val action: AgentChatAction? = null,
) : IllegalStateException(message)
