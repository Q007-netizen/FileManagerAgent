package com.example.filemanageragent.ui.feature.cleanup

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CleaningServices
import androidx.compose.material.icons.outlined.Description
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.filemanageragent.data.repository.FileRepository
import com.example.filemanageragent.domain.model.IndexedFile
import com.example.filemanageragent.ui.feature.files.formatFileSize
import com.example.filemanageragent.ui.feature.files.openFile
import com.example.filemanageragent.ui.feature.files.shareFile
import com.example.filemanageragent.ui.feature.preview.FilePreviewKind
import com.example.filemanageragent.ui.feature.preview.filePreviewKind
import com.example.filemanageragent.ui.feedback.LocalAppSnackbarController
import com.example.filemanageragent.ui.theme.FileManagerColors

@Composable
fun CleanupScreen(
    repository: FileRepository,
    onBack: () -> Unit,
    onOpenDetails: (Long) -> Unit,
    onPreviewFile: (Long) -> Unit,
    onPreviewZip: (Long) -> Unit,
    viewModel: CleanupViewModel = viewModel(factory = CleanupViewModel.factory(repository)),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val snackbar = LocalAppSnackbarController.current
    val reclaimableBytes = state.duplicates.sumOf { it.reclaimableBytes }
    val duplicateFileCount = state.duplicates.sumOf { it.files.size }
    val largeFileBytes = state.largeFiles.sumOf { it.sizeBytes }
    val listState = rememberLazyListState()
    var selectedSection by rememberSaveable { mutableStateOf(CleanupSection.Duplicates) }

    LaunchedEffect(selectedSection) {
        listState.scrollToItem(0)
    }

    val openFileAction: (IndexedFile) -> Unit = { file ->
        when (filePreviewKind(file)) {
            FilePreviewKind.ZIP -> onPreviewZip(file.id)
            FilePreviewKind.EXTERNAL -> {
                openFile(context, file)
                    .onSuccess { viewModel.recordOpened(file.id) }
                    .onFailure { snackbar.show(it.message ?: "无法打开文件") }
            }
            else -> onPreviewFile(file.id)
        }
    }
    val shareFileAction: (IndexedFile) -> Unit = { file ->
        shareFile(context, file).onFailure {
            snackbar.show(it.message ?: "无法分享文件")
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(FileManagerColors.Background),
    ) {
        CleanupTopBar(onBack = onBack)
        CleanupSectionSwitcher(
            selectedSection = selectedSection,
            duplicateGroupCount = state.duplicates.size,
            largeFileCount = state.largeFiles.size,
            onSectionSelected = { selectedSection = it },
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
        )
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            state = listState,
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            item(key = "cleanup-summary") {
                CleanupSummaryCard(
                    duplicateGroupCount = state.duplicates.size,
                    reclaimableBytes = reclaimableBytes,
                    largeFileCount = state.largeFiles.size,
                    hasDetectedDuplicates = state.hasDetectedDuplicates && !state.duplicateDetectionFailed,
                )
            }
            when (selectedSection) {
                CleanupSection.Duplicates -> {
                    item(key = "duplicate-scan") {
                        DuplicateScanCard(
                            isDetecting = state.isDetectingDuplicates,
                            hasDetected = state.hasDetectedDuplicates && !state.duplicateDetectionFailed,
                            message = state.message,
                            onDetect = viewModel::detectDuplicates,
                        )
                    }
                    item(key = "duplicate-header") {
                        CleanupSectionHeader(
                            title = "重复文件",
                            summary = if (state.hasDetectedDuplicates) {
                                "${state.duplicates.size} 组 · $duplicateFileCount 个文件"
                            } else {
                                "等待精确检测"
                            },
                            icon = Icons.Outlined.CleaningServices,
                            accent = FileManagerColors.Purple,
                            container = FileManagerColors.PurpleSoft,
                        )
                    }
                    when {
                        state.isDetectingDuplicates -> {
                            item(key = "duplicate-loading") {
                                CleanupStatusPanel(
                                    detected = false,
                                    isLoading = true,
                                    title = "正在分析重复文件",
                                    message = "正在计算候选文件的 SHA-256，请保持应用在前台。",
                                )
                            }
                        }
                        state.duplicateDetectionFailed -> {
                            item(key = "duplicate-error") {
                                CleanupStatusPanel(
                                    detected = false,
                                    isLoading = false,
                                    title = "重复文件检测未完成",
                                    message = state.message ?: "请检查文件访问权限后重新检测。",
                                )
                            }
                        }
                        !state.hasDetectedDuplicates -> {
                            item(key = "duplicate-pending") {
                                CleanupStatusPanel(
                                    detected = false,
                                    isLoading = false,
                                    title = "尚未执行精确检测",
                                    message = "检测只读取文件内容，不会自动移动或删除任何文件。",
                                )
                            }
                        }
                        state.duplicates.isEmpty() -> {
                            item(key = "duplicate-empty") {
                                CleanupStatusPanel(
                                    detected = true,
                                    isLoading = false,
                                    title = "未发现完全相同的文件",
                                    message = "当前已索引文件中没有可安全合并的重复项。",
                                )
                            }
                        }
                        else -> {
                            items(state.duplicates, key = { "duplicate-${it.sha256}" }) { group ->
                                DuplicateGroupCard(
                                    group = group,
                                    onOpen = openFileAction,
                                    onShare = shareFileAction,
                                    onToggleFavorite = viewModel::toggleFavorite,
                                    onDetails = onOpenDetails,
                                )
                            }
                        }
                    }
                }

                CleanupSection.LargeFiles -> {
                    item(key = "large-file-header") {
                        CleanupSectionHeader(
                            title = "大文件",
                            summary = "超过 500 MB · ${state.largeFiles.size} 个 · ${formatFileSize(largeFileBytes)}",
                            icon = Icons.Outlined.Description,
                            accent = FileManagerColors.Amber,
                            container = FileManagerColors.AmberSoft,
                        )
                    }
                    if (state.largeFiles.isEmpty()) {
                        item(key = "large-file-empty") {
                            CleanupStatusPanel(
                                detected = true,
                                isLoading = false,
                                title = "没有需要重点检查的大文件",
                                message = "当前没有超过 500 MB 的已索引文件。",
                            )
                        }
                    } else {
                        item(key = "large-file-list") {
                            LargeFileListCard(
                                files = state.largeFiles,
                                onOpen = openFileAction,
                                onShare = shareFileAction,
                                onToggleFavorite = viewModel::toggleFavorite,
                                onDetails = onOpenDetails,
                            )
                        }
                    }
                }
            }
        }
    }
}
