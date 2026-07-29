package com.example.filemanageragent.ui.feature.timeline

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.filemanageragent.data.repository.FileRepository
import com.example.filemanageragent.domain.model.IndexedFile
import com.example.filemanageragent.ui.feature.files.openFile
import com.example.filemanageragent.ui.feature.preview.FilePreviewKind
import com.example.filemanageragent.ui.feature.preview.filePreviewKind
import com.example.filemanageragent.ui.theme.FileManagerColors
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.ChronoUnit

@Composable
fun TimelineRoute(
    repository: FileRepository,
    onBack: () -> Unit,
    onOpenDetails: (Long) -> Unit,
    onPreviewFile: (Long) -> Unit,
    onPreviewZip: (Long) -> Unit,
    onLocateFile: (Long) -> Unit,
    viewModel: TimelineViewModel = viewModel(factory = TimelineViewModel.factory(repository)),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current

    TimelineScreen(
        state = state,
        onBack = onBack,
        onSelectFilter = viewModel::selectFilter,
        onOpenFile = { file ->
            when (filePreviewKind(file)) {
                FilePreviewKind.ZIP -> onPreviewZip(file.id)
                FilePreviewKind.EXTERNAL -> {
                    openFile(context, file)
                        .onSuccess { viewModel.recordOpened(file.id) }
                        .onFailure { Toast.makeText(context, it.message ?: "无法打开文件", Toast.LENGTH_SHORT).show() }
                }
                else -> onPreviewFile(file.id)
            }
        },
        onOpenDetails = onOpenDetails,
        onLocateFile = onLocateFile,
    )
}

@Composable
fun TimelineScreen(
    state: TimelineUiState,
    onBack: () -> Unit,
    onSelectFilter: (String) -> Unit,
    onOpenFile: (IndexedFile) -> Unit,
    onOpenDetails: (Long) -> Unit,
    onLocateFile: (Long) -> Unit,
) {
    var advancedFilter by remember { mutableStateOf(TimelineAdvancedFilter()) }
    var showFilterSheet by remember { mutableStateOf(false) }
    var showStatsSheet by remember { mutableStateOf(false) }
    val displayedEvents = remember(state.events, advancedFilter) {
        state.events.filter { it.matches(advancedFilter) }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(FileManagerColors.Background),
    ) {
        TimelineTopBar(
            hasActiveFilters = advancedFilter.isActive,
            onBack = onBack,
            onOpenFilters = { showFilterSheet = true },
        )
        TimelineFilterBar(
            filters = state.filters,
            selectedFilter = state.selectedFilter,
            onSelectFilter = onSelectFilter,
        )
        Box(modifier = Modifier.weight(1f)) {
            if (state.isLoading) {
                TimelineLoadingList()
            } else {
                TimelineList(
                    events = displayedEvents,
                    totalEventCount = state.totalEventCount,
                    summary = state.summary,
                    onOpenFile = onOpenFile,
                    onOpenDetails = onOpenDetails,
                    onLocateFile = onLocateFile,
                    onOpenSummary = { showStatsSheet = true },
                )
            }
        }
    }

    if (showFilterSheet) {
        TimelineFilterSheet(
            currentFilter = advancedFilter,
            onDismiss = { showFilterSheet = false },
            onApply = {
                advancedFilter = it
                showFilterSheet = false
            },
        )
    }
    if (showStatsSheet) {
        TimelineStatsSheet(
            summary = state.summary,
            onDismiss = { showStatsSheet = false },
        )
    }
}

private fun TimelineEventUi.matches(filter: TimelineAdvancedFilter): Boolean {
    if (filter.agentOnly && !isAgentOperation) return false
    if (filter.source != "全部来源" && source != filter.source) return false
    if (filter.fileType != "全部类型" && timelineFileGroup(fileName) != filter.fileType) return false
    if (!matchesOperationFilter(action, filter.operationType)) return false
    return matchesTimeRange(occurredAtMillis, filter.timeRange)
}

private fun matchesOperationFilter(action: String, filter: String): Boolean = when (filter) {
    "全部操作" -> true
    "修改" -> action == "修改" || action == "重命名"
    "回收站" -> action == "移入回收站" || action == "恢复" || action == "永久删除"
    "收藏" -> action == "收藏" || action == "取消收藏"
    else -> action == filter
}

private fun matchesTimeRange(timestamp: Long, filter: String): Boolean {
    val zoneId = ZoneId.systemDefault()
    val eventDate = Instant.ofEpochMilli(timestamp).atZone(zoneId).toLocalDate()
    val today = LocalDate.now(zoneId)
    return when (filter) {
        "今天" -> eventDate == today
        "近 7 天" -> !eventDate.isBefore(today.minus(6, ChronoUnit.DAYS))
        "近 30 天" -> !eventDate.isBefore(today.minus(29, ChronoUnit.DAYS))
        else -> true
    }
}
