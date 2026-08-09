package com.example.filemanageragent.ui.feature.agent

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.speech.RecognizerIntent
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AttachFile
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.StopCircle
import androidx.compose.material.icons.automirrored.outlined.Send
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.filemanageragent.data.repository.FileRepository
import com.example.filemanageragent.data.repository.AuthRepository
import com.example.filemanageragent.data.repository.AgentRepository
import com.example.filemanageragent.data.repository.AgentMessageFileRepository
import com.example.filemanageragent.data.repository.AttachmentRepository
import com.example.filemanageragent.data.repository.ConversationRepository
import com.example.filemanageragent.data.repository.CloudIndexSyncRepository
import com.example.filemanageragent.data.repository.AgentPlanExecutionRepository
import com.example.filemanageragent.data.remote.AttachmentDto
import com.example.filemanageragent.data.remote.AttachmentParseStatus
import com.example.filemanageragent.data.remote.AgentAction
import com.example.filemanageragent.data.remote.AgentPlanDto
import com.example.filemanageragent.data.remote.AgentRoute
import com.example.filemanageragent.data.security.SecureApiKeyStore
import com.example.filemanageragent.data.preferences.AppPreferencesStore
import com.example.filemanageragent.domain.model.IndexedFile
import com.example.filemanageragent.ui.FileMateAppIcon
import com.example.filemanageragent.ui.feature.common.EmptyState
import com.example.filemanageragent.ui.feature.files.CategoryAssignmentDialog
import com.example.filemanageragent.ui.feature.files.FileListItem
import com.example.filemanageragent.ui.feature.files.openFile
import com.example.filemanageragent.ui.feature.files.shareFile
import com.example.filemanageragent.ui.feature.files.shareFiles
import com.example.filemanageragent.ui.feature.agent.speech.AndroidSpeechToTextEngine
import com.example.filemanageragent.ui.feature.agent.speech.SpeechRecognitionErrorCode
import com.example.filemanageragent.ui.feature.agent.speech.SpeechRecognitionState
import com.example.filemanageragent.ui.feature.agent.speech.appendRecognizedText
import com.example.filemanageragent.ui.feature.preview.FilePreviewKind
import com.example.filemanageragent.ui.feature.preview.filePreviewKind
import kotlinx.coroutines.launch
import kotlinx.coroutines.yield

@Composable
fun AgentScreen(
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
    initialAttachmentFileId: Long? = null,
    onBack: () -> Unit,
    onOpenApiKey: () -> Unit,
    onOpenDetails: (Long) -> Unit,
    onPreviewFile: (Long) -> Unit,
    onPreviewZip: (Long) -> Unit,
    viewModel: AgentViewModel = viewModel(
        factory = AgentViewModel.factory(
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
        )
    ),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val preferences by preferencesStore.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val conversationListState = rememberLazyListState()
    val isImeVisible = WindowInsets.ime.getBottom(LocalDensity.current) > 0
    val speechEngine = remember(context) { AndroidSpeechToTextEngine(context.applicationContext) }
    val speechState by speechEngine.state.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val coroutineScope = rememberCoroutineScope()
    var voiceBaseCommand by rememberSaveable { mutableStateOf("") }
    var latestPartialText by rememberSaveable { mutableStateOf("") }
    var pendingPermissionBase by rememberSaveable { mutableStateOf<String?>(null) }
    var externalVoiceBase by rememberSaveable { mutableStateOf<String?>(null) }
    var permissionDenialCount by rememberSaveable { mutableIntStateOf(0) }
    var showPermissionSettingsDialog by rememberSaveable { mutableStateOf(false) }
    var consumedInitialAttachmentFileId by remember { mutableStateOf<Long?>(null) }
    var expandedRelatedFileMessageIds by rememberSaveable(state.conversationId) {
        mutableStateOf(emptyList<String>())
    }
    var resultFiltersByMessage by remember(state.conversationId) {
        mutableStateOf<Map<String, AgentResultFilter>>(emptyMap())
    }
    var resultSortsByMessage by remember(state.conversationId) {
        mutableStateOf<Map<String, AgentResultSort>>(emptyMap())
    }
    var resultSelectionMessageId by remember(state.conversationId) {
        mutableStateOf<String?>(null)
    }
    var selectedResultFileIds by remember(state.conversationId) {
        mutableStateOf<Set<Long>>(emptySet())
    }
    var categoryAssignmentFileIds by remember { mutableStateOf<Set<Long>>(emptySet()) }
    val isVoiceActive = speechState is SpeechRecognitionState.Preparing ||
        speechState is SpeechRecognitionState.Listening ||
        speechState is SpeechRecognitionState.Processing
    val displayedCommand = when (val currentSpeechState = speechState) {
        is SpeechRecognitionState.Listening -> appendRecognizedText(
            voiceBaseCommand,
            currentSpeechState.partialText,
        )
        SpeechRecognitionState.Processing -> appendRecognizedText(
            voiceBaseCommand,
            latestPartialText,
        )
        else -> state.command
    }

    LaunchedEffect(initialAttachmentFileId) {
        val fileId = initialAttachmentFileId ?: return@LaunchedEffect
        if (consumedInitialAttachmentFileId == fileId) return@LaunchedEffect
        consumedInitialAttachmentFileId = fileId
        viewModel.addIndexedFileToChat(fileId)
    }

    LaunchedEffect(state.candidateRoute) {
        if (state.candidateRoute != null) {
            resultSelectionMessageId = null
            selectedResultFileIds = emptySet()
            categoryAssignmentFileIds = emptySet()
        }
    }

    LaunchedEffect(state.batchOperationMessage) {
        val message = state.batchOperationMessage ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(message)
        viewModel.consumeBatchOperationMessage()
    }

    LaunchedEffect(
        state.messages.size,
        state.isLoading,
        state.pendingPlan?.planId,
        state.results.size,
        isImeVisible,
    ) {
        // Wait for the LazyColumn to finish measuring after either a new message
        // or an IME height change, then keep the latest conversation content visible.
        yield()
        val targetIndex = conversationListState.layoutInfo.totalItemsCount - 1
        if (targetIndex >= 0) {
            try {
                conversationListState.animateScrollToItem(targetIndex)
            } catch (_: IndexOutOfBoundsException) {
                // The list can shrink while a different conversation is being restored.
            } catch (_: IllegalArgumentException) {
                // Ignore a stale layout index and let the next state update scroll again.
            }
        }
    }

    val speechLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        val base = externalVoiceBase
        externalVoiceBase = null
        if (result.resultCode == Activity.RESULT_OK) {
            val spoken = result.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()
            if (!spoken.isNullOrBlank() && base != null) {
                viewModel.updateCommand(appendRecognizedText(base, spoken))
            }
        }
    }
    val microphonePermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (granted) {
            permissionDenialCount = 0
            voiceBaseCommand = pendingPermissionBase ?: state.command
            pendingPermissionBase = null
            latestPartialText = ""
            speechEngine.start()
        } else {
            pendingPermissionBase = null
            val activity = context as? Activity
            val canExplainAgain = activity != null && ActivityCompat.shouldShowRequestPermissionRationale(
                activity,
                Manifest.permission.RECORD_AUDIO,
            )
            val permanentlyDenied = permissionDenialCount > 0 && !canExplainAgain
            permissionDenialCount++
            if (permanentlyDenied) {
                showPermissionSettingsDialog = true
            } else {
                coroutineScope.launch {
                    snackbarHostState.showSnackbar("需要麦克风权限才能使用语音输入，再次点击可重新授权")
                }
            }
        }
    }

    LaunchedEffect(speechState) {
        when (val currentSpeechState = speechState) {
            is SpeechRecognitionState.Listening -> {
                latestPartialText = currentSpeechState.partialText
            }
            is SpeechRecognitionState.Result -> {
                viewModel.updateCommand(
                    appendRecognizedText(voiceBaseCommand, currentSpeechState.text),
                )
                latestPartialText = ""
            }
            is SpeechRecognitionState.Error -> {
                latestPartialText = ""
                if (currentSpeechState.code == SpeechRecognitionErrorCode.SERVICE_UNAVAILABLE) {
                    externalVoiceBase = voiceBaseCommand
                    val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                        putExtra(
                            RecognizerIntent.EXTRA_LANGUAGE_MODEL,
                            RecognizerIntent.LANGUAGE_MODEL_FREE_FORM,
                        )
                        putExtra(RecognizerIntent.EXTRA_LANGUAGE, "zh-CN")
                        putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, false)
                        putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3)
                        putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)
                        putExtra(RecognizerIntent.EXTRA_PROMPT, "请说出文件查找命令")
                    }
                    runCatching { speechLauncher.launch(intent) }
                        .onFailure {
                            externalVoiceBase = null
                            snackbarHostState.showSnackbar(currentSpeechState.message)
                        }
                } else {
                    snackbarHostState.showSnackbar(currentSpeechState.message)
                }
            }
            else -> Unit
        }
    }

    LaunchedEffect(
        state.isConversationReadOnly,
        state.isLoading,
        state.isUploading,
        state.isBatchOperating,
        state.isAttachmentPickerVisible,
    ) {
        if (
            state.isConversationReadOnly ||
            state.isLoading ||
            state.isUploading ||
            state.isBatchOperating ||
            state.isAttachmentPickerVisible
        ) {
            speechEngine.cancel()
        }
    }

    DisposableEffect(lifecycleOwner, speechEngine) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP) speechEngine.cancel()
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            speechEngine.cancel()
            speechEngine.release()
        }
    }

    val attachmentLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        uris.forEach { uri ->
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION,
                )
            }
        }
        if (uris.isNotEmpty()) {
            viewModel.uploadAttachments(uris)
        }
    }
    val moveTargetLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocumentTree()
    ) { uri ->
        if (uri == null) {
            viewModel.onMoveTargetSelectionCancelled()
        } else {
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION or
                        Intent.FLAG_GRANT_WRITE_URI_PERMISSION,
                )
            }
            viewModel.decidePlan(
                confirmed = true,
                moveTargetTreeUri = uri.toString(),
            )
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                // Shrink only the usable chat area when the keyboard opens. The
                // top app bar remains anchored while the input bar stays above IME.
                .imePadding()
        ) {
            AgentTopBar(
                conversationTitle = state.conversationTitle,
                isCreatingConversation = state.isCreatingConversation,
                actionsEnabled = !state.isCreatingConversation &&
                    !state.isLoading &&
                    !state.isUploading &&
                    !state.isBatchOperating &&
                    !state.isProcessingPlan &&
                    !isVoiceActive &&
                    state.conversationActionId == null,
                onBack = {
                    speechEngine.cancel()
                    onBack()
                },
                onOpenHistory = viewModel::openConversationHistory,
                onCreateConversation = viewModel::createNewConversation,
            )
        when {
            state.hasSearched && state.results.isEmpty() && state.messages.isEmpty() -> EmptyState(
                title = "没有找到匹配文件",
                message = "试试缩短关键词，或换一种说法描述文件名、备注和分类。",
                modifier = Modifier.weight(1f),
            )
            state.messages.isNotEmpty() || state.results.isNotEmpty() || state.isLoading -> LazyColumn(
                modifier = Modifier.weight(1f),
                state = conversationListState,
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                state.messages.forEach { message ->
                    val isActiveCandidateMessage = state.candidateRoute != null &&
                        message.id == state.messages.lastOrNull()?.id
                    item(key = "message-${message.id}") {
                        AgentMessageBubble(
                            message = message,
                            onConfigureApiKey = onOpenApiKey,
                        )
                    }
                    if (message.relatedFiles.isNotEmpty()) {
                        val areRelatedFilesExpanded = message.id in expandedRelatedFileMessageIds
                        val selectedResultFilter = resultFiltersByMessage[message.id]
                            ?: AgentResultFilter.ALL
                        val selectedResultSort = resultSortsByMessage[message.id]
                            ?: AgentResultSort.RELEVANCE
                        val filteredRelatedFiles = filterAndSortAgentResults(
                            files = message.relatedFiles,
                            filter = selectedResultFilter,
                            sort = selectedResultSort,
                        )
                        val isBatchSelectionMessage = resultSelectionMessageId == message.id
                        val filteredFileIds = filteredRelatedFiles.map(IndexedFile::id).toSet()
                        val selectedResultFiles = message.relatedFiles.filter {
                            it.id in selectedResultFileIds
                        }
                        val visibleRelatedFiles = filteredRelatedFiles.take(
                            visibleAgentRelatedFileCount(
                                totalCount = filteredRelatedFiles.size,
                                isExpanded = areRelatedFilesExpanded,
                            )
                        )
                        item(key = "result-summary-${message.id}") {
                            AgentResultWorkbench(
                                totalCount = message.relatedFiles.size,
                                filteredCount = filteredRelatedFiles.size,
                                availableFilters = availableAgentResultFilters(message.relatedFiles),
                                selectedFilter = selectedResultFilter,
                                selectedSort = selectedResultSort,
                                selectionMode = isBatchSelectionMessage,
                                selectionEnabled = state.candidateRoute == null &&
                                    !state.isLoading &&
                                    !state.isUploading &&
                                    !state.isProcessingPlan &&
                                    !state.isBatchOperating,
                                onFilterSelected = { selected ->
                                    resultFiltersByMessage = resultFiltersByMessage +
                                        (message.id to selected)
                                    expandedRelatedFileMessageIds =
                                        expandedRelatedFileMessageIds - message.id
                                    if (isBatchSelectionMessage) selectedResultFileIds = emptySet()
                                },
                                onSortSelected = { selected ->
                                    resultSortsByMessage = resultSortsByMessage +
                                        (message.id to selected)
                                    expandedRelatedFileMessageIds =
                                        expandedRelatedFileMessageIds - message.id
                                },
                                onSelectionModeToggle = {
                                    if (isBatchSelectionMessage) {
                                        resultSelectionMessageId = null
                                        selectedResultFileIds = emptySet()
                                    } else {
                                        resultSelectionMessageId = message.id
                                        selectedResultFileIds = emptySet()
                                        expandedRelatedFileMessageIds =
                                            expandedRelatedFileMessageIds + message.id
                                    }
                                },
                            )
                        }
                        if (isBatchSelectionMessage) {
                            item(key = "result-batch-actions-${message.id}") {
                                val allFilteredSelected = filteredFileIds.isNotEmpty() &&
                                    filteredFileIds.all(selectedResultFileIds::contains)
                                val favoriteActionAdds = selectedResultFiles.isEmpty() ||
                                    selectedResultFiles.any { !it.isFavorite }
                                AgentResultBatchActions(
                                    selectedCount = selectedResultFiles.size,
                                    filteredCount = filteredRelatedFiles.size,
                                    allFilteredSelected = allFilteredSelected,
                                    favoriteActionAdds = favoriteActionAdds,
                                    enabled = !state.isBatchOperating,
                                    onToggleAll = {
                                        selectedResultFileIds = toggleAllAgentResultSelection(
                                            selectedIds = selectedResultFileIds,
                                            filteredIds = filteredFileIds,
                                        )
                                    },
                                    onCategorize = {
                                        if (preferences.customFileCategories.isEmpty()) {
                                            coroutineScope.launch {
                                                snackbarHostState.showSnackbar("请先在首页新建虚拟分类")
                                            }
                                        } else {
                                            categoryAssignmentFileIds = selectedResultFileIds
                                        }
                                    },
                                    onShare = {
                                        shareFiles(context, selectedResultFiles)
                                            .onSuccess {
                                                resultSelectionMessageId = null
                                                selectedResultFileIds = emptySet()
                                            }
                                            .onFailure { error ->
                                                coroutineScope.launch {
                                                    snackbarHostState.showSnackbar(
                                                        error.message ?: "无法分享所选文件"
                                                    )
                                                }
                                            }
                                    },
                                    onFavorite = {
                                        viewModel.setBatchFavorite(
                                            fileIds = selectedResultFileIds,
                                            favorite = favoriteActionAdds,
                                        )
                                        resultSelectionMessageId = null
                                        selectedResultFileIds = emptySet()
                                    },
                                )
                            }
                        }
                        items(
                            items = visibleRelatedFiles,
                            key = { file -> "message-result-${message.id}-${file.id}" },
                        ) { file ->
                                val isCandidateFile = isActiveCandidateMessage &&
                                    state.candidateFiles.any { candidate ->
                                        candidate.fileUid == file.fileUid
                                    }
                                FileListItem(
                                    file = file,
                                    onOpen = {
                                        when (filePreviewKind(file)) {
                                            FilePreviewKind.ZIP -> onPreviewZip(file.id)
                                            FilePreviewKind.EXTERNAL -> {
                                                openFile(context, file)
                                                    .onSuccess { viewModel.recordOpened(file.id) }
                                                    .onFailure {
                                                        coroutineScope.launch {
                                                            snackbarHostState.showSnackbar(
                                                                it.message ?: "无法打开文件"
                                                            )
                                                        }
                                                    }
                                            }
                                            else -> onPreviewFile(file.id)
                                        }
                                    },
                                    onShare = { shareFile(context, file) },
                                    onToggleFavorite = { viewModel.toggleFavorite(file.id) },
                                    onDetails = { onOpenDetails(file.id) },
                                    isSelectionMode = isCandidateFile || isBatchSelectionMessage,
                                    isSelected = if (isCandidateFile) {
                                        file.fileUid in state.selectedCandidateUids
                                    } else {
                                        file.id in selectedResultFileIds
                                    },
                                    isSingleSelection = isCandidateFile &&
                                        state.candidateRoute == AgentRoute.RENAME,
                                    selectionEnabled = !state.isLoading && !state.isBatchOperating,
                                    onSelectionToggle = {
                                        if (isCandidateFile) {
                                            viewModel.toggleCandidateSelection(file.fileUid)
                                        } else {
                                            selectedResultFileIds = toggleAgentResultSelection(
                                                selectedIds = selectedResultFileIds,
                                                fileId = file.id,
                                            )
                                        }
                                    },
                                    onAddToChat = if (!isCandidateFile &&
                                        !state.isUploading && state.attachments.size < 5
                                    ) {
                                        {
                                            val uri = android.net.Uri.parse(file.uri)
                                            if (uri.scheme == "content") {
                                                runCatching {
                                                    context.contentResolver.takePersistableUriPermission(
                                                        uri,
                                                        Intent.FLAG_GRANT_READ_URI_PERMISSION,
                                                    )
                                                }
                                            }
                                            viewModel.addFileToChat(uri)
                                        }
                                    } else null,
                                )
                        }
                        if (filteredRelatedFiles.size > CollapsedAgentRelatedFileCount) {
                            item(key = "result-toggle-${message.id}") {
                                AgentRelatedFilesToggle(
                                    totalCount = filteredRelatedFiles.size,
                                    isExpanded = areRelatedFilesExpanded,
                                    onToggle = {
                                        expandedRelatedFileMessageIds = if (areRelatedFilesExpanded) {
                                            expandedRelatedFileMessageIds - message.id
                                        } else {
                                            expandedRelatedFileMessageIds + message.id
                                        }
                                    },
                                )
                            }
                        }
                    }
                }
                if (state.isLoading) {
                    item(key = "agent-thinking") {
                        AgentThinkingBubble()
                    }
                }
                state.candidateRoute?.let { route ->
                    item(key = "agent-candidates-$route") {
                        AgentCandidateSelectionActions(
                            route = route,
                            selectedCount = state.selectedCandidateUids.size,
                            isSubmitting = state.isLoading,
                            onSubmit = viewModel::submitCandidateSelection,
                            onDismiss = viewModel::dismissCandidateSelection,
                        )
                    }
                }
                state.pendingPlan?.let { plan ->
                    item(key = "plan-${plan.planId}") {
                        AgentPlanCard(
                            plan = plan,
                            fileNames = plan.affectedFileIds.mapNotNull { fileId ->
                                state.results.firstOrNull { it.id == fileId }?.displayName
                                    ?: state.messages.asReversed().firstNotNullOfOrNull { message ->
                                        message.relatedFiles
                                            .firstOrNull { it.id == fileId }
                                            ?.displayName
                                    }
                            },
                            isProcessing = state.isProcessingPlan,
                            isResume = plan.planId == state.interruptedPlanId,
                            onConfirm = {
                                if (plan.planId == state.interruptedPlanId) {
                                    viewModel.resumeInterruptedPlan()
                                } else if (plan.action == AgentAction.MOVE) {
                                    moveTargetLauncher.launch(null)
                                } else {
                                    viewModel.decidePlan(true)
                                }
                            },
                            onReject = { viewModel.decidePlan(false) },
                        )
                    }
                }
            }
                else -> AgentWelcome(
                    modifier = Modifier.weight(1f),
                    enabled = !isVoiceActive,
                    onSuggestion = { suggestion ->
                        viewModel.updateCommand(suggestion)
                        viewModel.search()
                    },
                )
        }
        state.error?.let { Text(it, modifier = Modifier.padding(horizontal = 16.dp), color = MaterialTheme.colorScheme.error) }
        if (state.isConversationReadOnly) {
            ArchivedConversationBanner(onNewConversation = viewModel::createNewConversation)
        }
        if (state.attachments.isNotEmpty()) {
            AttachmentQueue(
                attachments = state.attachments,
                onRemove = viewModel::removeAttachment,
            )
        }
            AgentInputBar(
                command = displayedCommand,
                onCommandChange = viewModel::updateCommand,
                onSearch = viewModel::search,
                onAttach = viewModel::openAttachmentPicker,
                isUploading = state.isUploading,
                isParsingAttachments = state.attachments.any {
                    it.parseStatus == AttachmentParseStatus.QUEUED ||
                        it.parseStatus == AttachmentParseStatus.PARSING
                },
                isSending = state.isLoading || state.isBatchOperating,
                isReadOnly = state.isConversationReadOnly,
                voiceState = speechState,
                onVoice = {
                    when (speechState) {
                        SpeechRecognitionState.Preparing -> Unit
                        is SpeechRecognitionState.Listening -> speechEngine.stop()
                        SpeechRecognitionState.Processing -> Unit
                        else -> {
                            voiceBaseCommand = state.command
                            latestPartialText = ""
                            if (
                                ContextCompat.checkSelfPermission(
                                    context,
                                    Manifest.permission.RECORD_AUDIO,
                                ) == PackageManager.PERMISSION_GRANTED
                            ) {
                                speechEngine.start()
                            } else {
                                pendingPermissionBase = state.command
                                microphonePermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                            }
                        }
                    }
                },
            )
        if (state.isAttachmentPickerVisible) {
            AgentAttachmentPicker(
                files = state.attachmentPickerFiles,
                customCategories = state.attachmentPickerCustomCategories,
                isLoading = state.isLoadingAttachmentPicker,
                remainingSlots = (5 - state.attachments.size).coerceAtLeast(0),
                existingAttachmentKeys = state.attachments
                    .map { "${it.fileName}:${it.sizeBytes}" }
                    .toSet(),
                onDismiss = viewModel::closeAttachmentPicker,
                onSelect = { files ->
                    val uris = files.mapNotNull { file ->
                        runCatching { android.net.Uri.parse(file.uri) }.getOrNull()
                    }
                    uris.forEach { uri ->
                        if (uri.scheme == "content") {
                            runCatching {
                                context.contentResolver.takePersistableUriPermission(
                                    uri,
                                    Intent.FLAG_GRANT_READ_URI_PERMISSION,
                                )
                            }
                        }
                    }
                    viewModel.closeAttachmentPicker()
                    viewModel.uploadAttachments(uris)
                },
                onSystemPicker = {
                    viewModel.closeAttachmentPicker()
                    attachmentLauncher.launch(arrayOf("*/*"))
                },
            )
            }
        }
        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .imePadding()
                .padding(horizontal = 16.dp, vertical = 96.dp),
        )
    }
    if (state.isConversationHistoryVisible) {
        ConversationHistorySheet(
            conversations = state.conversations,
            currentConversationId = state.conversationId,
            isLoading = state.isLoadingHistory || state.isCreatingConversation,
            actionConversationId = state.conversationActionId,
            error = state.historyError,
            onDismiss = viewModel::closeConversationHistory,
            onRefresh = viewModel::refreshConversationHistory,
            onNewConversation = viewModel::createNewConversation,
            onSelect = viewModel::selectConversation,
            onRename = viewModel::renameConversation,
            onDelete = viewModel::deleteConversation,
        )
    }
    if (categoryAssignmentFileIds.isNotEmpty()) {
        CategoryAssignmentDialog(
            categories = preferences.customFileCategories,
            selectedFileIds = categoryAssignmentFileIds,
            membershipChangesEnabled = !state.isBatchOperating,
            onMembershipChanged = { category, assigned ->
                viewModel.setBatchCategoryMembership(
                    categoryId = category.id,
                    fileIds = categoryAssignmentFileIds,
                    assigned = assigned,
                )
            },
            onDismiss = {
                categoryAssignmentFileIds = emptySet()
                resultSelectionMessageId = null
                selectedResultFileIds = emptySet()
            },
        )
    }
    if (showPermissionSettingsDialog) {
        AlertDialog(
            onDismissRequest = { showPermissionSettingsDialog = false },
            title = { Text("允许麦克风权限") },
            text = { Text("语音输入需要麦克风权限。请在系统设置中允许 FileMate 使用麦克风。") },
            confirmButton = {
                TextButton(
                    onClick = {
                        showPermissionSettingsDialog = false
                        val intent = Intent(
                            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                            Uri.parse("package:${context.packageName}"),
                        )
                        runCatching { context.startActivity(intent) }
                            .onFailure {
                                coroutineScope.launch {
                                    snackbarHostState.showSnackbar("无法打开应用设置，请手动检查麦克风权限")
                                }
                            }
                    },
                ) {
                    Text("前往设置")
                }
            },
            dismissButton = {
                TextButton(onClick = { showPermissionSettingsDialog = false }) {
                    Text("暂不")
                }
            },
        )
    }
}

@Composable
private fun AgentCandidateSelectionActions(
    route: AgentRoute,
    selectedCount: Int,
    isSubmitting: Boolean,
    onSubmit: () -> Unit,
    onDismiss: () -> Unit,
) {
    val isSingleSelection = route == AgentRoute.RENAME
    Column(
        modifier = Modifier.fillMaxWidth().padding(top = 2.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text(
            text = if (isSingleSelection) {
                "请在文件卡片中选择一个文件"
            } else {
                "请直接点击文件卡片进行多选，最多选择 30 个"
            },
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = if (selectedCount == 0) "尚未选择" else "已选择 $selectedCount 个",
                style = MaterialTheme.typography.labelLarge,
                color = if (selectedCount == 0) {
                    MaterialTheme.colorScheme.onSurfaceVariant
                } else {
                    MaterialTheme.colorScheme.primary
                },
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = onDismiss, enabled = !isSubmitting) { Text("取消") }
                Button(
                    onClick = onSubmit,
                    enabled = selectedCount > 0 && !isSubmitting,
                ) {
                    Text(if (isSubmitting) "提交中" else "继续")
                }
            }
        }
    }
}

@Composable
private fun AgentWelcome(
    modifier: Modifier = Modifier,
    enabled: Boolean,
    onSuggestion: (String) -> Unit,
) {
    Column(
        modifier = modifier.fillMaxWidth().padding(horizontal = 20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        FileMateAppIcon(
            modifier = Modifier.size(74.dp),
            cornerRadius = 24.dp,
            contentDescription = "FileMate Agent",
        )
        Text("想找什么文件？", style = MaterialTheme.typography.headlineSmall, modifier = Modifier.padding(top = 18.dp))
        Text(
            "可以按文件名、类型、备注进行搜索，也可以点击麦克风直接说出来。",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 7.dp),
        )
        LazyRow(
            contentPadding = PaddingValues(top = 18.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            items(listOf("最近下载的 PDF", "我的简历", "项目压缩包")) { suggestion ->
                Surface(
                    onClick = { onSuggestion(suggestion) },
                    enabled = enabled,
                    color = MaterialTheme.colorScheme.surface,
                    shape = RoundedCornerShape(12.dp),
                    shadowElevation = 1.dp,
                ) {
                    Row(modifier = Modifier.padding(horizontal = 11.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Outlined.Search, contentDescription = null, modifier = Modifier.size(15.dp), tint = MaterialTheme.colorScheme.primary)
                        Text(suggestion, style = MaterialTheme.typography.labelMedium, modifier = Modifier.padding(start = 5.dp))
                    }
                }
            }
        }
    }
}

@Composable
internal fun AgentInputBar(
    command: String,
    onCommandChange: (String) -> Unit,
    onSearch: () -> Unit,
    onVoice: () -> Unit,
    onAttach: () -> Unit,
    isUploading: Boolean,
    isParsingAttachments: Boolean,
    isSending: Boolean,
    isReadOnly: Boolean,
    voiceState: SpeechRecognitionState,
) {
    val isPreparingVoice = voiceState is SpeechRecognitionState.Preparing
    val isListening = voiceState is SpeechRecognitionState.Listening
    val isProcessingVoice = voiceState is SpeechRecognitionState.Processing
    val isVoiceActive = isPreparingVoice || isListening || isProcessingVoice
    val canAttach = !isUploading && !isSending && !isReadOnly && !isVoiceActive
    val canStartVoice = !isUploading && !isSending && !isReadOnly
    val canSend = command.isNotBlank() &&
        !isParsingAttachments &&
        !isSending &&
        !isReadOnly &&
        !isVoiceActive

    Surface(
        modifier = Modifier.fillMaxWidth().padding(12.dp),
        color = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(14.dp),
        shadowElevation = 0.dp,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(6.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                IconButton(onClick = onAttach, enabled = canAttach) {
                    if (isUploading) {
                        CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                    } else {
                        Icon(Icons.Outlined.AttachFile, contentDescription = "添加附件")
                    }
                }
                OutlinedTextField(
                    value = command,
                    onValueChange = onCommandChange,
                    modifier = Modifier.weight(1f),
                    placeholder = {
                        Text(if (isReadOnly) "归档会话不可继续发送" else "描述要查找的文件")
                    },
                    maxLines = 2,
                    enabled = !isSending && !isReadOnly,
                    readOnly = isVoiceActive,
                    shape = RoundedCornerShape(10.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        unfocusedBorderColor = Color.Transparent,
                        focusedBorderColor = MaterialTheme.colorScheme.primary.copy(alpha = .35f),
                        unfocusedContainerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = .7f),
                        focusedContainerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = .7f),
                    ),
                )
                IconButton(
                    onClick = onVoice,
                    enabled = isListening || (!isPreparingVoice && !isProcessingVoice && canStartVoice),
                    modifier = Modifier.background(
                        if (isListening) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.primaryContainer
                        },
                        CircleShape,
                    ),
                ) {
                    when {
                        isPreparingVoice -> CircularProgressIndicator(
                            modifier = Modifier
                                .size(20.dp)
                                .semantics { contentDescription = "正在准备离线语音模型" },
                            strokeWidth = 2.dp,
                        )
                        isProcessingVoice -> CircularProgressIndicator(
                            modifier = Modifier
                                .size(20.dp)
                                .semantics { contentDescription = "正在识别" },
                            strokeWidth = 2.dp,
                        )
                        isListening -> Icon(
                            Icons.Outlined.StopCircle,
                            contentDescription = "正在聆听，点击停止",
                            tint = MaterialTheme.colorScheme.onPrimary,
                        )
                        else -> Icon(
                            Icons.Outlined.Mic,
                            contentDescription = "语音输入",
                            tint = MaterialTheme.colorScheme.primary,
                        )
                    }
                }
                IconButton(
                    onClick = onSearch,
                    enabled = canSend,
                    modifier = Modifier.background(
                        if (canSend) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.surfaceVariant
                        },
                        CircleShape,
                    ),
                ) {
                    Icon(
                        Icons.AutoMirrored.Outlined.Send,
                        contentDescription = when {
                            isVoiceActive -> "语音识别完成后可发送"
                            isParsingAttachments -> "等待附件解析完成"
                            else -> "搜索"
                        },
                        tint = if (canSend) {
                            MaterialTheme.colorScheme.onPrimary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                    )
                }
            }
            if (isVoiceActive) {
                Text(
                    text = when {
                        isPreparingVoice -> "正在准备离线语音模型…首次使用可能需要几秒钟"
                        isListening -> "正在聆听…再次点击麦克风即可停止"
                        else -> "正在识别…"
                    },
                    modifier = Modifier
                        .padding(start = 52.dp, top = 2.dp, bottom = 4.dp)
                        .semantics { liveRegion = LiveRegionMode.Polite },
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
        }
    }
}

@Composable
private fun ArchivedConversationBanner(onNewConversation: () -> Unit) {
    Surface(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = .55f),
        shape = RoundedCornerShape(14.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(start = 14.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                "这条会话已归档，仅供查看",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSecondaryContainer,
                modifier = Modifier.weight(1f),
            )
            TextButton(onClick = onNewConversation) { Text("新建会话") }
        }
    }
}

@Composable
private fun AgentPlanCard(
    plan: AgentPlanDto,
    fileNames: List<String>,
    isProcessing: Boolean,
    isResume: Boolean,
    onConfirm: () -> Unit,
    onReject: () -> Unit,
) {
    Card(
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = .55f),
        ),
        shape = RoundedCornerShape(18.dp),
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    Icons.Outlined.CheckCircle,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                )
                Text(
                    "待确认操作",
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.padding(start = 8.dp),
                )
            }
            Text(plan.summary, modifier = Modifier.padding(top = 10.dp))
            Text(
                plan.action.displayLabel(),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(top = 6.dp),
            )
            plan.reason?.takeIf { it.isNotBlank() }?.let {
                Text(
                    it,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 6.dp),
                )
            }
            Text(
                "涉及 ${plan.affectedFileIds.size} 个文件",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 8.dp),
            )
            plan.parameterDescription()?.let { description ->
                Text(
                    description,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 4.dp),
                )
            }
            fileNames.take(5).forEach { fileName ->
                Text(
                    "• $fileName",
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.padding(top = 3.dp),
                )
            }
            if (fileNames.size > 5) {
                Text(
                    "另有 ${fileNames.size - 5} 个文件",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 3.dp),
                )
            }
            if (plan.requiresConfirmation) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.End),
                ) {
                    OutlinedButton(onClick = onReject, enabled = !isProcessing) {
                        Text("拒绝")
                    }
                    Button(onClick = onConfirm, enabled = !isProcessing) {
                        Text(if (isProcessing) "处理中…" else if (isResume) "继续执行" else "确认执行")
                    }
                }
            }
        }
    }
}

private fun AgentAction.displayLabel(): String = when (this) {
    AgentAction.RENAME -> "重命名文件"
    AgentAction.MOVE -> "移动文件"
    AgentAction.MOVE_TO_TRASH -> "移入回收站"
    AgentAction.TOGGLE_FAVORITE -> "修改收藏状态"
    AgentAction.ADD_TO_VIRTUAL_CATEGORY -> "加入虚拟分类"
    AgentAction.REMOVE_FROM_VIRTUAL_CATEGORY -> "移出虚拟分类"
    AgentAction.CREATE_VIRTUAL_CATEGORY -> "创建虚拟分类"
    AgentAction.SEARCH -> "查找文件"
    AgentAction.CLEANUP_SUGGESTION -> "清理建议"
    AgentAction.ANSWER_ONLY -> "仅回答"
}

private fun AgentPlanDto.parameterDescription(): String? = when (action) {
    AgentAction.RENAME ->
        parameters["newName"]?.asString?.let { "新名称：$it" }
    AgentAction.MOVE ->
        "确认后将打开系统目录选择器，目标目录不会由大模型决定"
    AgentAction.TOGGLE_FAVORITE -> when (parameters["favorite"]?.asBoolean) {
        true -> "目标状态：已收藏"
        false -> "目标状态：未收藏"
        null -> null
    }
    AgentAction.ADD_TO_VIRTUAL_CATEGORY,
    AgentAction.REMOVE_FROM_VIRTUAL_CATEGORY ->
        parameters["categoryName"]?.asString?.let { "分类：$it" }
            ?: parameters["categoryId"]?.asString?.let { "分类 ID：$it" }
    AgentAction.CREATE_VIRTUAL_CATEGORY ->
        parameters["categoryName"]?.asString?.let { "分类：$it" }
    AgentAction.MOVE_TO_TRASH ->
        "文件将进入 FileMate 安全回收站，可在保留期内恢复"
    AgentAction.SEARCH,
    AgentAction.CLEANUP_SUGGESTION,
    AgentAction.ANSWER_ONLY -> null
}

@Composable
private fun AttachmentQueue(
    attachments: List<AttachmentDto>,
    onRemove: (String) -> Unit,
) {
    LazyRow(
        modifier = Modifier.fillMaxWidth(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        items(attachments, key = { it.attachmentId }) { attachment ->
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.secondaryContainer,
            ) {
                Row(
                    modifier = Modifier.padding(start = 12.dp, end = 3.dp, top = 3.dp, bottom = 3.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.widthIn(max = 180.dp)) {
                        Text(
                            attachment.fileName,
                            style = MaterialTheme.typography.labelMedium,
                            maxLines = 1,
                        )
                        Text(
                            attachment.parseStatus.chatLabel(),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = .75f),
                            maxLines = 1,
                        )
                    }
                    IconButton(
                        onClick = { onRemove(attachment.attachmentId) },
                        modifier = Modifier.size(32.dp),
                    ) {
                        Icon(
                            Icons.Outlined.Close,
                            contentDescription = "移除附件",
                            modifier = Modifier.size(17.dp),
                        )
                    }
                }
            }
        }
    }
}

private fun AttachmentParseStatus.chatLabel(): String = when (this) {
    AttachmentParseStatus.QUEUED -> "等待解析"
    AttachmentParseStatus.PARSING -> "正在解析"
    AttachmentParseStatus.READY -> "已解析"
    AttachmentParseStatus.TRUNCATED -> "已解析 · 内容较长"
    AttachmentParseStatus.UNSUPPORTED -> "不支持解析"
    AttachmentParseStatus.FAILED -> "解析失败"
    AttachmentParseStatus.DELETED -> "附件已删除"
}
