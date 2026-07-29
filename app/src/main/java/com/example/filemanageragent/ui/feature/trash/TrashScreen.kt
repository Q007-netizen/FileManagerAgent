package com.example.filemanageragent.ui.feature.trash

import android.widget.Toast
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
import com.example.filemanageragent.data.preferences.AppPreferencesStore
import com.example.filemanageragent.data.repository.FileRepository
import com.example.filemanageragent.domain.model.TrashItem
import com.example.filemanageragent.ui.feature.files.formatFileSize
import com.example.filemanageragent.ui.theme.FileManagerColors

@Composable
fun TrashScreen(
    repository: FileRepository,
    preferencesStore: AppPreferencesStore,
    viewModel: TrashViewModel = viewModel(
        factory = TrashViewModel.factory(repository, preferencesStore),
    ),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var selectedIds by remember { mutableStateOf(emptySet<Long>()) }
    var showSettings by remember { mutableStateOf(false) }
    var detailsTarget by remember { mutableStateOf<TrashItem?>(null) }
    var deleteTargets by remember { mutableStateOf<List<TrashItem>>(emptyList()) }
    var isClearingTrash by remember { mutableStateOf(false) }

    LaunchedEffect(state.items.map { it.id }) {
        selectedIds = selectedIds.intersect(state.items.mapTo(mutableSetOf()) { it.id })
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
        TrashTopBar(onOpenSettings = { showSettings = true })
        TrashSummaryCard(
            items = state.items,
            retentionPeriod = state.retentionPeriod,
            modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 6.dp),
        )
        if (state.items.isEmpty()) {
            TrashEmptyState(
                retentionPeriod = state.retentionPeriod,
                modifier = Modifier.weight(1f),
            )
        } else {
            TrashSelectionHeader(
                itemCount = state.items.size,
                selectedCount = selectedIds.size,
                onToggleAll = {
                    selectedIds = if (selectedIds.size == state.items.size) {
                        emptySet()
                    } else {
                        state.items.mapTo(mutableSetOf()) { it.id }
                    }
                },
                onClearTrash = {
                    isClearingTrash = true
                    deleteTargets = state.items
                },
            )
            Box(modifier = Modifier.weight(1f)) {
                TrashFileList(
                    items = state.items,
                    selectedIds = selectedIds,
                    enabled = !state.isWorking,
                    onToggleSelection = { id ->
                        selectedIds = if (id in selectedIds) selectedIds - id else selectedIds + id
                    },
                    onShowDetails = { detailsTarget = it },
                    onRestore = { viewModel.restore(it.id) },
                    onDelete = {
                        isClearingTrash = false
                        deleteTargets = listOf(it)
                    },
                )
                TrashBatchActionBar(
                    selectedCount = selectedIds.size,
                    enabled = !state.isWorking,
                    onRestore = {
                        if (selectedIds.isEmpty()) {
                            Toast.makeText(context, "请先选择文件", Toast.LENGTH_SHORT).show()
                        } else {
                            viewModel.restore(selectedIds)
                        }
                    },
                    onDelete = {
                        if (selectedIds.isEmpty()) {
                            Toast.makeText(context, "请先选择文件", Toast.LENGTH_SHORT).show()
                        } else {
                            isClearingTrash = false
                            deleteTargets = state.items.filter { it.id in selectedIds }
                        }
                    },
                    modifier = Modifier.align(Alignment.BottomCenter),
                )
            }
        }
    }

    if (showSettings) {
        TrashSettingsDialog(
            retentionPeriod = state.retentionPeriod,
            isWorking = state.isWorking,
            onDismiss = { showSettings = false },
            onRetentionSelected = viewModel::setRetentionPeriod,
            onPurgeExpired = {
                viewModel.purgeExpired()
                showSettings = false
            },
        )
    }

    detailsTarget?.let { item ->
        TrashItemDetailDialog(
            item = item,
            onDismiss = { detailsTarget = null },
        )
    }

    if (deleteTargets.isNotEmpty()) {
        val totalSize = deleteTargets.sumOf { it.sizeBytes }
        AlertDialog(
            onDismissRequest = {
                deleteTargets = emptyList()
                isClearingTrash = false
            },
            title = {
                Text(
                    if (isClearingTrash) {
                        "清空回收站？"
                    } else {
                        "永久删除 ${deleteTargets.size} 个文件？"
                    },
                )
            },
            text = {
                Text("删除后无法恢复，预计释放 ${formatFileSize(totalSize)} 空间。")
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.permanentlyDelete(deleteTargets.map { it.id })
                        deleteTargets = emptyList()
                        isClearingTrash = false
                    },
                    enabled = !state.isWorking,
                ) {
                    Text("永久删除", color = FileManagerColors.Red)
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        deleteTargets = emptyList()
                        isClearingTrash = false
                    },
                ) { Text("取消") }
            },
        )
    }
}
