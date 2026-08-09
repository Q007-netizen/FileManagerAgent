package com.example.filemanageragent.ui.feature.agent

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.filemanageragent.data.remote.AgentAction
import com.example.filemanageragent.data.remote.AgentChatResponseType
import com.example.filemanageragent.data.remote.AgentChatResponseDto
import com.example.filemanageragent.data.remote.AgentRoute
import com.example.filemanageragent.data.remote.AgentPlanDto
import com.example.filemanageragent.data.remote.VirtualCategorySummaryDto
import com.example.filemanageragent.data.remote.ApiException
import com.example.filemanageragent.data.remote.AttachmentDto
import com.example.filemanageragent.data.remote.AttachmentParseStatus
import com.example.filemanageragent.data.remote.ConversationDto
import com.example.filemanageragent.data.remote.ConversationStatus
import com.example.filemanageragent.data.remote.MessageRole
import com.example.filemanageragent.data.remote.MessageContentType
import com.example.filemanageragent.data.remote.MessageStatus
import com.example.filemanageragent.data.remote.MessageDto
import com.example.filemanageragent.data.remote.PlanDecision
import com.example.filemanageragent.data.remote.PlanExecutionStatus
import com.example.filemanageragent.data.remote.PlanResultItemDto
import com.example.filemanageragent.data.remote.PlanResultRequest
import com.example.filemanageragent.data.remote.PrincipalType
import com.example.filemanageragent.data.remote.toLocalActivityQueryOrNull
import com.example.filemanageragent.data.preferences.AppPreferencesStore
import com.example.filemanageragent.data.preferences.CustomFileCategory
import com.example.filemanageragent.data.repository.AgentRepository
import com.example.filemanageragent.data.repository.AgentMessageFileRepository
import com.example.filemanageragent.data.repository.AttachmentRepository
import com.example.filemanageragent.data.repository.AuthRepository
import com.example.filemanageragent.data.repository.ConversationRepository
import com.example.filemanageragent.data.repository.CloudIndexSyncRepository
import com.example.filemanageragent.data.repository.AgentPlanExecutionRepository
import com.example.filemanageragent.data.repository.AgentPlanExecutionStage
import com.example.filemanageragent.data.repository.FileRepository
import com.example.filemanageragent.data.security.SecureApiKeyStore
import com.example.filemanageragent.domain.model.IndexedFile
import com.example.filemanageragent.domain.model.FileActivity
import java.time.Instant
import java.util.UUID
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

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
    val response: AgentChatResponseDto,
    val route: AgentRoute = AgentRoute.CHAT,
    val responseType: AgentChatResponseType = AgentChatResponseType.ANSWER,
)

private data class ConversationHistorySnapshot(
    val messages: List<MessageDto>,
    val relatedFilesByMessage: Map<String, List<IndexedFile>>,
)

private data class AttachmentPickerSnapshot(
    val files: List<IndexedFile>,
    val customCategories: List<CustomFileCategory>,
)

data class AgentUiState(
    val command: String = "",
    val results: List<IndexedFile> = emptyList(),
    val messages: List<AgentChatEntry> = emptyList(),
    val attachments: List<AttachmentDto> = emptyList(),
    val isAttachmentPickerVisible: Boolean = false,
    val isLoadingAttachmentPicker: Boolean = true,
    val attachmentPickerFiles: List<IndexedFile> = emptyList(),
    val attachmentPickerCustomCategories: List<CustomFileCategory> = emptyList(),
    val pendingPlan: AgentPlanDto? = null,
    val candidateRoute: AgentRoute? = null,
    val candidateQuery: String? = null,
    val candidateFiles: List<IndexedFile> = emptyList(),
    val selectedCandidateUids: Set<String> = emptySet(),
    val interruptedPlanId: String? = null,
    val interruptedMoveTargetUri: String? = null,
    val conversationId: String? = null,
    val conversationTitle: String = "新会话",
    val isConversationReadOnly: Boolean = false,
    val conversations: List<ConversationDto> = emptyList(),
    val hasSearched: Boolean = false,
    val isLoading: Boolean = false,
    val isUploading: Boolean = false,
    val isProcessingPlan: Boolean = false,
    val isBatchOperating: Boolean = false,
    val batchOperationMessage: String? = null,
    val isCreatingConversation: Boolean = false,
    val isLoadingHistory: Boolean = false,
    val conversationActionId: String? = null,
    val isConversationHistoryVisible: Boolean = false,
    val historyError: String? = null,
    val error: String? = null,
)

@OptIn(ExperimentalCoroutinesApi::class)
class AgentViewModel(
    private val fileRepository: FileRepository,
    private val authRepository: AuthRepository,
    private val conversationRepository: ConversationRepository,
    private val attachmentRepository: AttachmentRepository,
    private val agentRepository: AgentRepository,
    private val agentMessageFileRepository: AgentMessageFileRepository,
    private val apiKeyStore: SecureApiKeyStore,
    private val preferencesStore: AppPreferencesStore,
    private val cloudIndexSyncRepository: CloudIndexSyncRepository,
    private val agentPlanExecutionRepository: AgentPlanExecutionRepository,
) : ViewModel() {
    private val _uiState = MutableStateFlow(AgentUiState())
    val uiState: StateFlow<AgentUiState> = _uiState.asStateFlow()
    private val executionIdsByPlanId = mutableMapOf<String, String>()
    private val confirmedPlanIds = mutableSetOf<String>()

    init {
        viewModelScope.launch {
            uiState
                .map { state: AgentUiState -> state.isAttachmentPickerVisible }
                .distinctUntilChanged()
                .flatMapLatest { isVisible: Boolean ->
                    val snapshotFlow: Flow<AttachmentPickerSnapshot?> = if (!isVisible) {
                        flowOf<AttachmentPickerSnapshot?>(null)
                    } else {
                        combine(
                            fileRepository.observeAllFiles(),
                            preferencesStore.state,
                        ) { files, preferences ->
                            AttachmentPickerSnapshot(
                                files = files,
                                customCategories = preferences.customFileCategories,
                            )
                        }
                    }
                    snapshotFlow
                }
                .flowOn(Dispatchers.Default)
                .collect { snapshot: AttachmentPickerSnapshot? ->
                    _uiState.update { current ->
                        if (!current.isAttachmentPickerVisible || snapshot == null) {
                            current.copy(
                                isLoadingAttachmentPicker = true,
                                attachmentPickerFiles = emptyList(),
                                attachmentPickerCustomCategories = emptyList(),
                            )
                        } else {
                            current.copy(
                                isLoadingAttachmentPicker = false,
                                attachmentPickerFiles = snapshot.files,
                                attachmentPickerCustomCategories = snapshot.customCategories,
                            )
                        }
                    }
                }
        }
        viewModelScope.launch {
            agentPlanExecutionRepository.observeInterrupted().collect { interrupted ->
                val recovery = interrupted.firstOrNull() ?: return@collect
                executionIdsByPlanId[recovery.plan.planId] = recovery.clientExecutionId
                confirmedPlanIds += recovery.plan.planId
                _uiState.update { state ->
                    if (state.pendingPlan != null) state else state.copy(
                        pendingPlan = recovery.plan,
                        interruptedPlanId = recovery.plan.planId,
                        interruptedMoveTargetUri = recovery.targetTreeUri,
                        messages = state.messages + AgentChatEntry(
                            id = "interrupted-${recovery.plan.planId}",
                            content = "上次文件操作被中断。请检查目标文件当前状态，确认后再继续；已完成的项目不会重复执行。",
                            isUser = false,
                        ),
                    )
                }
            }
        }
    }

    fun updateCommand(value: String) = _uiState.update { it.copy(command = value, error = null) }

    fun openAttachmentPicker() = _uiState.update {
        it.copy(
            isAttachmentPickerVisible = true,
            isLoadingAttachmentPicker = true,
            error = null,
        )
    }

    fun closeAttachmentPicker() = _uiState.update {
        it.copy(isAttachmentPickerVisible = false)
    }

    fun search() = viewModelScope.launch {
        val query = uiState.value.command.trim()
        if (query.isEmpty() || uiState.value.isLoading) return@launch
        val selectedFileUids = if (query == uiState.value.candidateQuery) {
            uiState.value.candidateFiles
                .filter { it.fileUid in uiState.value.selectedCandidateUids }
                .map(IndexedFile::fileUid)
        } else {
            emptyList()
        }
        if (uiState.value.isConversationReadOnly) {
            _uiState.update { state ->
                state.copy(messages = state.messages + AgentChatEntry(
                    id = "archived-conversation-${System.nanoTime()}",
                    content = "这条历史会话已经归档，无法继续发送。请新建会话后再告诉我你的需求。",
                    isUser = false,
                ))
            }
            return@launch
        }

        val attachments = uiState.value.attachments
        val pendingUserId = "local-${System.nanoTime()}"
        _uiState.update { state ->
            state.copy(
                command = "",
                isLoading = true,
                error = null,
                messages = state.messages + AgentChatEntry(
                    id = pendingUserId,
                    content = query,
                    isUser = true,
                    attachments = attachments,
                ),
            )
        }

        runCatching {
            val session = authRepository.ensureSession().getOrThrow()
            val apiKey = if (session.principalType == PrincipalType.GUEST) {
                apiKeyStore.load()?.takeIf(String::isNotBlank)
                    ?: throw AgentConversationException(
                        "你还没有配置 DeepSeek API Key。配置后，我才能帮你分析和整理文件。",
                        AgentChatAction.CONFIGURE_API_KEY,
                    )
            } else null
            val conversationId = ensureConversation()
            val deviceId = cloudIndexSyncRepository.ensureCurrentDeviceId().getOrThrow()
            val preferences = preferencesStore.state.value
            val categorySummaries = preferencesStore.currentCustomFileCategories().map { category ->
                VirtualCategorySummaryDto(
                    categoryId = category.id,
                    name = category.name,
                    fileCount = category.fileIds.size,
                )
            }
            val turnId = UUID.randomUUID().toString()
            val chat = agentRepository.chat(
                conversationId = conversationId,
                content = query,
                deviceId = deviceId,
                clientMessageId = turnId,
                selectedFileUids = selectedFileUids,
                attachmentIds = attachments.map(AttachmentDto::attachmentId),
                virtualCategories = categorySummaries,
                deepSeekApiKey = apiKey,
                assistantTone = preferences.agentTone,
                customToneInstruction = preferences.customAgentToneInstruction,
            ).getOrThrow()

            if (chat.responseType == AgentChatResponseType.LOCAL_ACTIVITY_QUERY_PLAN) {
                val localQuery = chat.activityQueryPlan?.toLocalActivityQueryOrNull()
                    ?: throw AgentConversationException("服务端返回了无效的时间线查询计划。")
                val activities = fileRepository.queryActivities(localQuery)
                    .distinctBy(FileActivity::id)
                    .take(MAX_CANDIDATE_FILES)
                val files = fileRepository.findFilesByIds(
                    activities.mapNotNull(FileActivity::fileId).distinct()
                )
                val response = agentRepository.chat(
                    conversationId = conversationId,
                    content = query,
                    deviceId = deviceId,
                    clientMessageId = turnId,
                    activityCandidates = activities,
                    attachmentIds = attachments.map(AttachmentDto::attachmentId),
                    deepSeekApiKey = apiKey,
                    activityQueryPlanId = localQuery.activityQueryPlanId,
                    virtualCategories = categorySummaries,
                    assistantTone = preferences.agentTone,
                    customToneInstruction = preferences.customAgentToneInstruction,
                ).getOrThrow()
                AgentRequestResult(
                    conversationId = conversationId,
                    candidates = files,
                    requestedLocalFiles = true,
                    mutatingOperationRequested = false,
                    response = response,
                    route = response.route,
                    responseType = response.responseType,
                )
            } else {
                val localFiles = fileRepository.findFilesByUids(
                    chat.files.map { it.fileUid }.distinct()
                )
                val assistant = chat.assistantMessage ?: MessageDto(
                    id = "assistant-${UUID.randomUUID()}",
                    role = MessageRole.ASSISTANT,
                    content = chat.answer.orEmpty(),
                    contentType = MessageContentType.TEXT,
                    status = MessageStatus.COMPLETED,
                    files = chat.files,
                    createdAt = Instant.now().toString(),
                )
                AgentRequestResult(
                    conversationId = conversationId,
                    candidates = localFiles,
                    requestedLocalFiles = chat.route !in setOf(AgentRoute.CHAT, AgentRoute.ACTIVITY),
                    mutatingOperationRequested = chat.route in setOf(
                        AgentRoute.DELETE_FILE,
                        AgentRoute.RENAME,
                        AgentRoute.MOVE,
                        AgentRoute.FAVORITE,
                        AgentRoute.CATEGORY,
                    ),
                    response = chat.copy(
                        userMessageId = chat.userMessageId ?: turnId,
                        assistantMessage = assistant.copy(files = chat.files.ifEmpty { assistant.files }),
                    ),
                    route = chat.route,
                    responseType = chat.responseType,
                )
            }
        }.onSuccess { result ->
            val response = result.response
            val assistant = response.assistantMessage ?: MessageDto(
                id = "assistant-${UUID.randomUUID()}",
                role = MessageRole.ASSISTANT,
                content = response.answer.orEmpty(),
                contentType = MessageContentType.TEXT,
                status = MessageStatus.COMPLETED,
                files = response.files,
                createdAt = Instant.now().toString(),
            )
            val plan = response.plan ?: assistant.plan
            val fileUids = (
                response.files.map { it.fileUid } +
                    assistant.files.map { it.fileUid } +
                    assistant.relatedFiles.orEmpty().map { it.fileUid } +
                    plan?.affectedFiles.orEmpty().map { it.fileUid }
                ).distinct()
            val resolved = (result.candidates + fileRepository.findFilesByUids(fileUids))
                .distinctBy(IndexedFile::fileUid)
            if (resolved.isNotEmpty()) {
                runCatching {
                    agentMessageFileRepository.replaceMessageFiles(
                        conversationId = result.conversationId,
                        messageId = assistant.id,
                        fileIds = resolved.map(IndexedFile::id),
                    )
                }
            }
            updateConversationTitleFrom(query)
            val candidateRoute = result.route.takeIf { route ->
                result.responseType == AgentChatResponseType.FILE_LIST &&
                    route in SELECTABLE_CANDIDATE_ROUTES
            }
            _uiState.update { state ->
                state.copy(
                    conversationId = result.conversationId,
                    messages = state.messages.map { message ->
                        if (message.id == pendingUserId) {
                            message.copy(id = response.userMessageId ?: message.id)
                        }
                        else message
                    } + AgentChatEntry(
                        id = assistant.id,
                        content = assistant.content,
                        isUser = false,
                        relatedFiles = resolved,
                    ),
                    results = if (resolved.isEmpty()) state.results else resolved,
                    attachments = emptyList(),
                    pendingPlan = plan,
                    candidateRoute = candidateRoute,
                    candidateQuery = query.takeIf { candidateRoute != null },
                    candidateFiles = resolved.takeIf { candidateRoute != null }.orEmpty(),
                    selectedCandidateUids = emptySet(),
                    hasSearched = result.requestedLocalFiles,
                    isLoading = false,
                )
            }
            if (plan != null && !plan.requiresConfirmation) {
                _uiState.update { it.copy(isProcessingPlan = true) }
                startAndExecutePlan(plan)
            }
        }.onFailure { error ->
            val notice = error.toAssistantNotice()
            _uiState.update { state ->
                state.copy(
                    isLoading = false,
                    isProcessingPlan = false,
                    messages = state.messages + AgentChatEntry(
                        id = "assistant-notice-${System.nanoTime()}",
                        content = notice.message,
                        isUser = false,
                        action = notice.action,
                    ),
                )
            }
        }
    }

    fun toggleCandidateSelection(fileUid: String) {
        val state = uiState.value
        if (state.isLoading || state.candidateRoute == null) return
        val maxSelection = if (state.candidateRoute == AgentRoute.RENAME) 1 else MAX_CANDIDATE_FILES
        _uiState.update { current ->
            val selected = current.selectedCandidateUids.toMutableSet()
            if (!selected.add(fileUid)) {
                selected.remove(fileUid)
            } else if (maxSelection == 1) {
                selected.retainAll(setOf(fileUid))
            } else if (selected.size > maxSelection) {
                selected.remove(fileUid)
            }
            current.copy(selectedCandidateUids = selected)
        }
    }

    fun submitCandidateSelection() {
        val state = uiState.value
        val query = state.candidateQuery ?: return
        if (state.selectedCandidateUids.isEmpty() || state.isLoading) return
        _uiState.update { it.copy(command = query) }
        search()
    }

    fun dismissCandidateSelection() {
        _uiState.update {
            it.copy(
                candidateRoute = null,
                candidateQuery = null,
                candidateFiles = emptyList(),
                selectedCandidateUids = emptySet(),
            )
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
            val relatedFileIdsByMessage = persistedOrPlannedFileIds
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

    fun addFileToChat(uri: Uri) {
        if (uri.scheme != "content" && uri.scheme != "file") {
            _uiState.update { it.copy(error = "当前文件没有可读取的本地 URI") }
            return
        }
        uploadAttachment(uri)
    }

    fun addIndexedFileToChat(fileId: Long) = viewModelScope.launch {
        if (uiState.value.isUploading) return@launch
        if (uiState.value.isConversationReadOnly) {
            _uiState.update { it.copy(error = "历史会话已归档，请先新建会话") }
            return@launch
        }
        val file = fileRepository.findFilesByIds(listOf(fileId)).firstOrNull()
        if (file == null) {
            _uiState.update { it.copy(error = "文件不存在或已被移动") }
            return@launch
        }
        val uri = runCatching { Uri.parse(file.uri) }.getOrNull()
        if (uri == null || !canUploadUri(uri)) return@launch
        uploadAttachmentInternal(uri, manageUploadingState = true)
    }

    fun uploadAttachment(uri: Uri) = viewModelScope.launch {
        if (uiState.value.isUploading) return@launch
        if (!canUploadUri(uri)) return@launch
        uploadAttachmentInternal(uri, manageUploadingState = true)
    }

    fun uploadAttachments(uris: List<Uri>) = viewModelScope.launch {
        if (uiState.value.isUploading) return@launch
        val remaining = (5 - uiState.value.attachments.size).coerceAtLeast(0)
        if (remaining == 0) {
            _uiState.update { it.copy(error = "每条消息最多添加 5 个附件") }
            return@launch
        }
        val validUris = uris
            .filter(::canUploadUri)
            .distinctBy(Uri::toString)
            .take(remaining)
        if (validUris.isEmpty()) return@launch
        _uiState.update { it.copy(isUploading = true, error = null) }
        validUris.forEach { uri -> uploadAttachmentInternal(uri, manageUploadingState = false) }
        _uiState.update { it.copy(isUploading = false) }
    }

    private fun canUploadUri(uri: Uri): Boolean {
        if (uri.scheme == "content" || uri.scheme == "file") return true
        _uiState.update { it.copy(error = "当前文件没有可读取的本地 URI") }
        return false
    }

    private suspend fun uploadAttachmentInternal(uri: Uri, manageUploadingState: Boolean) {
        if (uiState.value.attachments.size >= 5) {
            _uiState.update { it.copy(error = "每条消息最多添加 5 个附件") }
            return
        }
        if (manageUploadingState) _uiState.update { it.copy(isUploading = true, error = null) }
        var uploaded: AttachmentDto? = null
        try {
            authRepository.ensureSession().getOrThrow()
            val conversationId = ensureConversation()
            uploaded = attachmentRepository.uploadAttachment(conversationId, uri).getOrThrow()
            _uiState.update {
                it.copy(
                    conversationId = conversationId,
                    attachments = (it.attachments + requireNotNull(uploaded)).take(5),
                )
            }
            val parsed = awaitAttachmentReady(requireNotNull(uploaded))
            _uiState.update {
                it.copy(
                    attachments = it.attachments.map { item ->
                        if (item.attachmentId == parsed.attachmentId) parsed else item
                    },
                    isUploading = if (manageUploadingState) false else it.isUploading,
                )
            }
        } catch (error: Throwable) {
            val current = uploaded?.let {
                attachmentRepository.getAttachment(it.attachmentId).getOrNull()
            }
            _uiState.update { state ->
                state.copy(
                    attachments = if (current == null) {
                        state.attachments
                    } else {
                        state.attachments.map { item ->
                            if (item.attachmentId == current.attachmentId) current else item
                        }
                    },
                    isUploading = if (manageUploadingState) false else state.isUploading,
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
        if (confirmed) {
            val conversationId = uiState.value.conversationId
                ?: run {
                    _uiState.update { it.copy(isProcessingPlan = false, error = "当前会话尚未准备完成") }
                    return@launch
                }
            val executionId = agentPlanExecutionRepository.prepare(
                conversationId = conversationId,
                plan = plan,
                targetTreeUri = moveTargetTreeUri,
            )
            executionIdsByPlanId[plan.planId] = executionId
        }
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
        val plan = uiState.value.pendingPlan
        if (plan?.action == AgentAction.MOVE) {
            decidePlan(false)
        } else {
            _uiState.update { it.copy(error = "已取消选择目标目录，移动计划尚未执行") }
        }
    }

    fun resumeInterruptedPlan() = viewModelScope.launch {
        val state = uiState.value
        val plan = state.pendingPlan?.takeIf { it.planId == state.interruptedPlanId } ?: return@launch
        if (state.isProcessingPlan) return@launch
        _uiState.update { it.copy(isProcessingPlan = true, error = null) }
        startAndExecutePlan(plan, state.interruptedMoveTargetUri)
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

    fun setBatchFavorite(fileIds: Set<Long>, favorite: Boolean) = viewModelScope.launch {
        if (fileIds.isEmpty() || uiState.value.isBatchOperating) return@launch
        _uiState.update { it.copy(isBatchOperating = true, batchOperationMessage = null) }
        val succeeded = mutableSetOf<Long>()
        fileIds.forEach { fileId ->
            runCatching { fileRepository.setFavorite(fileId, favorite) }
                .onSuccess { succeeded += fileId }
        }
        val failedCount = fileIds.size - succeeded.size
        _uiState.update { state ->
            state.copy(
                results = state.results.map { file ->
                    if (file.id in succeeded) file.copy(isFavorite = favorite) else file
                },
                messages = state.messages.map { message ->
                    message.copy(
                        relatedFiles = message.relatedFiles.map { file ->
                            if (file.id in succeeded) file.copy(isFavorite = favorite) else file
                        },
                    )
                },
                isBatchOperating = false,
                batchOperationMessage = batchOperationSummary(
                    action = if (favorite) "收藏" else "取消收藏",
                    successCount = succeeded.size,
                    failedCount = failedCount,
                ),
            )
        }
    }

    fun setBatchCategoryMembership(
        categoryId: String,
        fileIds: Set<Long>,
        assigned: Boolean,
    ) = viewModelScope.launch {
        if (fileIds.isEmpty() || uiState.value.isBatchOperating) return@launch
        _uiState.update { it.copy(isBatchOperating = true, batchOperationMessage = null) }
        preferencesStore.setFilesInCustomCategory(categoryId, fileIds, assigned)
            .onSuccess {
                _uiState.update {
                    it.copy(
                        isBatchOperating = false,
                        batchOperationMessage = if (assigned) {
                            "已将 ${fileIds.size} 个文件加入分类"
                        } else {
                            "已将 ${fileIds.size} 个文件移出分类"
                        },
                    )
                }
            }
            .onFailure { error ->
                _uiState.update {
                    it.copy(
                        isBatchOperating = false,
                        batchOperationMessage = error.message ?: "更新文件分类失败",
                    )
                }
            }
    }

    fun consumeBatchOperationMessage() {
        _uiState.update { it.copy(batchOperationMessage = null) }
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
        val finishedItems = agentPlanExecutionRepository.finishedItems(plan.planId)
        val recovering = uiState.value.interruptedPlanId == plan.planId
        val planFailure = if (plan.action == AgentAction.CREATE_VIRTUAL_CATEGORY) {
            preferencesStore.createOrAssignCustomCategory(
                categoryId = null,
                categoryName = plan.parameters["categoryName"]?.asString,
                fileIds = emptyList(),
                assigned = true,
                createIfMissing = true,
            ).exceptionOrNull()?.toAgentPlanExecutionError(plan.action)
        } else {
            null
        }
        val executedItems = when (plan.action) {
            AgentAction.CREATE_VIRTUAL_CATEGORY -> emptyList()
            AgentAction.ADD_TO_VIRTUAL_CATEGORY,
            AgentAction.REMOVE_FROM_VIRTUAL_CATEGORY ->
                executeCategoryPlan(plan, targets.resolved.map(ResolvedPlanTarget::fileId)).also { results ->
                    results.forEachIndexed { index, result ->
                        agentPlanExecutionRepository.finishItem(plan.planId, index, result)
                    }
                }
            else -> targets.resolved.mapIndexed { index, target ->
                val existing = finishedItems.getOrNull(index)
                val result = existing
                    ?: alreadyAppliedResult(plan, target, moveTargetTreeUri)?.takeIf { recovering }
                    ?: run {
                        agentPlanExecutionRepository.markItemInProgress(plan.planId, index)
                        executePlanItem(plan, target, moveTargetTreeUri)
                    }
                if (existing == null) {
                    agentPlanExecutionRepository.finishItem(plan.planId, index, result)
                }
                result
            }
        }
        val missingItems = if (recovering && plan.action == AgentAction.MOVE_TO_TRASH) {
            targets.missing.map { it.copy(success = true, errorCode = null, message = null) }
        } else {
            targets.missing
        }
        val items = executedItems + missingItems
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
            planFailure != null -> PlanExecutionStatus.FAILED
            plan.action == AgentAction.CREATE_VIRTUAL_CATEGORY -> PlanExecutionStatus.SUCCEEDED
            items.all { it.success } -> PlanExecutionStatus.SUCCEEDED
            items.none { it.success } -> PlanExecutionStatus.FAILED
            else -> PlanExecutionStatus.PARTIAL_SUCCESS
        }
        val completionMessage = buildPlanCompletionMessage(plan, status, items)
        agentPlanExecutionRepository.saveAndReport(
            plan.planId,
            PlanResultRequest(
                status = status,
                items = items,
                errorCode = planFailure?.code?.name,
                message = planFailure?.userMessage,
                completedAt = Instant.now().toString(),
            ),
        ).onSuccess {
            executionIdsByPlanId.remove(plan.planId)
            confirmedPlanIds.remove(plan.planId)
            _uiState.update {
                it.copy(
                    pendingPlan = null,
                    interruptedPlanId = null,
                    interruptedMoveTargetUri = null,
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
                "执行结果已安全保存在本机，将在网络恢复后自动重试上报。",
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
        agentPlanExecutionRepository.updateStage(
            planId = plan.planId,
            stage = AgentPlanExecutionStage.CLAIM_PENDING,
            targetTreeUri = moveTargetTreeUri,
        )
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
                agentPlanExecutionRepository.updateStage(
                    planId = plan.planId,
                    stage = AgentPlanExecutionStage.EXECUTING,
                    targetTreeUri = moveTargetTreeUri,
                )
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
                AgentAction.CREATE_VIRTUAL_CATEGORY ->
                    error("创建虚拟分类必须通过计划级执行入口处理")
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

    private fun alreadyAppliedResult(
        plan: AgentPlanDto,
        target: ResolvedPlanTarget,
        moveTargetTreeUri: String?,
    ): PlanResultItemDto? {
        val file = target.file ?: return null
        val applied = when (plan.action) {
            AgentAction.RENAME -> plan.parameters["newName"]?.asString?.let { requested ->
                file.displayName == resolveAgentRenameName(requested, file.displayName)
            } == true
            AgentAction.MOVE -> !moveTargetTreeUri.isNullOrBlank() && file.rootTreeUri == moveTargetTreeUri
            AgentAction.TOGGLE_FAVORITE ->
                plan.parameters["favorite"]?.asBoolean == file.isFavorite
            else -> false
        }
        return if (applied) {
            PlanResultItemDto(
                localFileId = target.fileId,
                deviceId = target.deviceId,
                fileUid = target.fileUid,
                success = true,
            )
        } else null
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
                uiState.value.interruptedPlanId != plan.planId &&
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
                    file = local,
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
        val file: IndexedFile? = null,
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
        private const val MAX_CANDIDATE_FILES = 30
        private const val MAX_VISIBLE_PLAN_FAILURES = 5
        private val SELECTABLE_CANDIDATE_ROUTES = setOf(
            AgentRoute.DELETE_FILE,
            AgentRoute.RENAME,
            AgentRoute.MOVE,
            AgentRoute.FAVORITE,
            AgentRoute.CATEGORY,
        )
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
            cloudIndexSyncRepository: CloudIndexSyncRepository,
            agentPlanExecutionRepository: AgentPlanExecutionRepository,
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
                    cloudIndexSyncRepository = cloudIndexSyncRepository,
                    agentPlanExecutionRepository = agentPlanExecutionRepository,
                ) as T
        }
    }
}

internal fun batchOperationSummary(
    action: String,
    successCount: Int,
    failedCount: Int,
): String = when {
    failedCount <= 0 -> "已${action} $successCount 个文件"
    successCount <= 0 -> "${action}失败，共 $failedCount 个文件未处理"
    else -> "已${action} $successCount 个文件，另有 $failedCount 个失败"
}

internal fun resolveAgentRenameName(
    requestedName: String,
    originalName: String?,
): String {
    val normalizedName = requestedName
        .trim()
        .trim('"', '\'', '“', '”')
    require(normalizedName.isNotBlank()) { "新文件名不能为空" }
    require(normalizedName != "." && normalizedName != "..") { "文件名不能是 . 或 .." }
    require('/' !in normalizedName && '\\' !in normalizedName) { "文件名不能包含路径分隔符" }
    require(normalizedName.none(Char::isISOControl)) { "文件名不能包含控制字符" }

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
