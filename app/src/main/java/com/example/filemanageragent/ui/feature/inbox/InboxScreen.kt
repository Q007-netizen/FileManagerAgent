package com.example.filemanageragent.ui.feature.inbox

import android.content.Intent
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.filemanageragent.data.repository.FileRepository
import com.example.filemanageragent.data.repository.LocalFileRepository
import com.example.filemanageragent.domain.model.IndexedFile
import com.example.filemanageragent.ui.feature.files.openFile
import com.example.filemanageragent.ui.feature.files.shareFile
import com.example.filemanageragent.ui.feature.preview.FilePreviewKind
import com.example.filemanageragent.ui.feature.preview.filePreviewKind
import com.example.filemanageragent.ui.theme.FileManagerColors
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

@Composable
fun InboxScreen(
    repository: FileRepository,
    onBack: () -> Unit,
    onOpenDetails: (Long) -> Unit,
    onPreviewFile: (Long) -> Unit,
    onPreviewZip: (Long) -> Unit,
    viewModel: InboxViewModel = viewModel(factory = InboxViewModel.factory(repository)),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var selectedScope by remember { mutableStateOf(InboxScope.PENDING) }
    var moveTargetId by remember { mutableStateOf<Long?>(null) }
    var trashTarget by remember { mutableStateOf<IndexedFile?>(null) }
    var showSuggestions by remember { mutableStateOf(false) }
    var showBatchConfirm by remember { mutableStateOf(false) }
    val openFromApp: (IndexedFile) -> Unit = { file ->
        when (filePreviewKind(file)) {
            FilePreviewKind.ZIP -> onPreviewZip(file.id)
            FilePreviewKind.EXTERNAL -> {
                openFile(context, file)
                    .onSuccess { viewModel.recordOpened(file.id) }
                    .onFailure { Toast.makeText(context, it.message ?: "没有可打开该文件的应用", Toast.LENGTH_SHORT).show() }
            }
            else -> onPreviewFile(file.id)
        }
    }

    val allInboxFiles = remember(state.pendingFiles, state.processedFiles) {
        (state.pendingFiles + state.processedFiles)
            .distinctBy { it.id }
            .sortedByDescending(::inboxTimestamp)
    }
    val displayedFiles = remember(allInboxFiles, state.pendingFiles, selectedScope) {
        filesForInboxScope(
            scope = selectedScope,
            allFiles = allInboxFiles,
            pendingFiles = state.pendingFiles,
        )
    }
    val batchTargets = remember(displayedFiles) { displayedFiles.filterNot { it.isProcessed } }

    val moveLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        val fileId = moveTargetId
        moveTargetId = null
        if (uri != null && fileId != null) {
            runCatching {
                LocalFileRepository.takeDirectoryPermission(
                    context.contentResolver,
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION,
                )
                viewModel.move(fileId, uri.toString())
            }.onFailure {
                Toast.makeText(context, it.message ?: "无法获得目录权限", Toast.LENGTH_SHORT).show()
            }
        }
    }

    LaunchedEffect(state.message) {
        state.message?.let {
            Toast.makeText(context, it, Toast.LENGTH_SHORT).show()
            viewModel.clearMessage()
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(FileManagerColors.Background),
    ) {
        InboxTopBar(
            selectedScope = selectedScope,
            onSelectScope = { selectedScope = it },
            onBack = onBack,
        )
        Box(modifier = Modifier.weight(1f)) {
            InboxFileList(
                files = displayedFiles,
                pendingFiles = state.pendingFiles,
                showSuggestion = selectedScope != InboxScope.PROCESSED,
                isWorking = state.isWorking,
                emptyTitle = inboxEmptyTitle(selectedScope),
                emptyMessage = inboxEmptyMessage(selectedScope),
                onViewSuggestions = { showSuggestions = true },
                onOpen = openFromApp,
                onMove = { file ->
                    moveTargetId = file.id
                    moveLauncher.launch(null)
                },
                onToggleFavorite = { viewModel.toggleFavorite(it.id) },
                onLater = {
                    Toast.makeText(context, "已保留在收件箱，可稍后继续处理", Toast.LENGTH_SHORT).show()
                },
                onDetails = { onOpenDetails(it.id) },
                onShare = { file ->
                    shareFile(context, file).onFailure {
                        Toast.makeText(context, it.message ?: "无法分享文件", Toast.LENGTH_SHORT).show()
                    }
                },
                onMarkProcessed = { viewModel.markProcessed(it.id) },
                onMoveToTrash = { trashTarget = it },
            )
            if (batchTargets.isNotEmpty()) {
                InboxBatchOrganizeBar(
                    fileCount = batchTargets.size,
                    enabled = !state.isWorking,
                    onClick = { showBatchConfirm = true },
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = 12.dp),
                )
            }
        }
    }

    if (showSuggestions) {
        AlertDialog(
            onDismissRequest = { showSuggestions = false },
            title = { Text("智能整理建议") },
            text = {
                Text(
                    if (state.pendingFiles.isEmpty()) {
                        "当前没有待整理文件。"
                    } else {
                        "${buildInboxSuggestion(state.pendingFiles)}。你可以逐个移动文件，或使用底部的一键整理将当前文件标记为已处理。"
                    },
                )
            },
            confirmButton = {
                TextButton(onClick = { showSuggestions = false }) { Text("知道了") }
            },
        )
    }

    if (showBatchConfirm) {
        AlertDialog(
            onDismissRequest = { showBatchConfirm = false },
            title = { Text("确认一键整理？") },
            text = { Text("将当前 ${batchTargets.size} 个文件标记为已处理。文件本身不会被删除或移动。") },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.markProcessed(batchTargets.map { it.id })
                        showBatchConfirm = false
                    },
                    enabled = batchTargets.isNotEmpty() && !state.isWorking,
                ) { Text("确认整理") }
            },
            dismissButton = {
                TextButton(onClick = { showBatchConfirm = false }) { Text("取消") }
            },
        )
    }

    trashTarget?.let { file ->
        AlertDialog(
            onDismissRequest = { trashTarget = null },
            title = { Text("移入回收站？") },
            text = { Text("“${file.displayName}”将移入安全回收站，并按照回收站设置自动清理。") },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.moveToTrash(file.id)
                        trashTarget = null
                    },
                    enabled = !state.isWorking,
                ) {
                    Text("确认", color = FileManagerColors.Red)
                }
            },
            dismissButton = {
                TextButton(onClick = { trashTarget = null }) { Text("取消") }
            },
        )
    }
}

private fun filesForInboxScope(
    scope: InboxScope,
    allFiles: List<IndexedFile>,
    pendingFiles: List<IndexedFile>,
): List<IndexedFile> {
    val zoneId = ZoneId.systemDefault()
    val today = LocalDate.now(zoneId)
    return when (scope) {
        InboxScope.ALL -> allFiles
        InboxScope.PENDING -> pendingFiles
        InboxScope.PROCESSED -> allFiles.filter { it.isProcessed }
        InboxScope.TODAY -> allFiles.filter {
            Instant.ofEpochMilli(inboxTimestamp(it)).atZone(zoneId).toLocalDate() == today
        }
        InboxScope.RECENT -> allFiles.filter {
            !Instant.ofEpochMilli(inboxTimestamp(it)).atZone(zoneId).toLocalDate().isBefore(today.minusDays(6))
        }
    }.sortedByDescending(::inboxTimestamp)
}

private fun inboxEmptyTitle(scope: InboxScope): String = when (scope) {
    InboxScope.PROCESSED -> "还没有已处理文件"
    InboxScope.TODAY -> "今天还没有新下载"
    InboxScope.RECENT -> "最近 7 天没有下载记录"
    else -> "收件箱已经整理完毕"
}

private fun inboxEmptyMessage(scope: InboxScope): String = when (scope) {
    InboxScope.PROCESSED -> "标记为已处理的下载文件会显示在这里。"
    InboxScope.TODAY, InboxScope.RECENT -> "可以切换到全部文件查看其他时间的记录。"
    else -> "新发现的下载文件会显示在这里。"
}
