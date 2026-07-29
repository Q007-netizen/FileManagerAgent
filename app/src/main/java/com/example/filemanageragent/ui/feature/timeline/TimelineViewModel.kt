package com.example.filemanageragent.ui.feature.timeline

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.filemanageragent.data.repository.FileRepository
import com.example.filemanageragent.domain.model.FileActivity
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

class TimelineViewModel(private val repository: FileRepository) : ViewModel() {
    private val selectedFilter = MutableStateFlow("全部")
    private val filters = TimelineUiState().filters

    val uiState: StateFlow<TimelineUiState> = combine(
        repository.observeActivities(),
        repository.observeActivityFiles(),
        selectedFilter,
    ) { activities, files, filter ->
        val filesById = files.associateBy { it.id }
        val filesByUri = files.associateBy { it.uri }
        val uniquelyNamedFiles = files
            .groupBy { it.displayName }
            .mapNotNull { (_, matches) -> matches.singleOrNull() }
            .associateBy { it.displayName }
        val allEvents = activities.map { activity ->
            val source = activitySource(activity)
            val dateTime = Instant.ofEpochMilli(activity.occurredAtMillis).atZone(zoneId)
            TimelineEventUi(
                id = activity.id,
                occurredAtMillis = activity.occurredAtMillis,
                time = timeFormatter.format(dateTime),
                day = if (dateTime.toLocalDate() == LocalDate.now(zoneId)) "今天" else dayFormatter.format(dateTime),
                action = activity.action,
                fileName = activity.fileName,
                detail = activity.detail,
                source = source,
                isAgentOperation = source == "Agent",
                file = activity.fileId?.let(filesById::get)
                    ?: activity.fileUri?.let(filesByUri::get)
                    ?: uniquelyNamedFiles[activity.fileName],
            )
        }
        val filteredEvents = allEvents.filter { event -> matchesPrimaryFilter(event.action, filter) }

        TimelineUiState(
            selectedFilter = filter,
            filters = filters,
            events = filteredEvents,
            summary = buildTodaySummary(allEvents),
            totalEventCount = allEvents.size,
            isLoading = false,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), TimelineUiState())

    fun selectFilter(filter: String) {
        selectedFilter.update { filter }
    }

    fun recordOpened(fileId: Long) = viewModelScope.launch { repository.recordFileOpened(fileId) }

    companion object {
        private val zoneId = ZoneId.systemDefault()
        private val timeFormatter = DateTimeFormatter.ofPattern("HH:mm", Locale.CHINA)
        private val dayFormatter = DateTimeFormatter.ofPattern("MM-dd", Locale.CHINA)
        private val organizedActions = setOf(
            "收藏",
            "取消收藏",
            "标记已处理",
            "重命名",
            "移动",
            "移入回收站",
            "恢复",
            "永久删除",
            "解压预览",
        )
        private val manualActions = setOf(
            "收藏",
            "取消收藏",
            "重命名",
            "移动",
            "移入回收站",
            "恢复",
            "永久删除",
        )

        private fun matchesPrimaryFilter(action: String, filter: String): Boolean = when (filter) {
            "全部" -> true
            "修改" -> action == "修改" || action == "重命名"
            "整理记录" -> action in organizedActions
            else -> action == filter
        }

        private fun activitySource(activity: FileActivity): String = when {
            activity.detail.contains("Agent", ignoreCase = true) -> "Agent"
            activity.action == "新增" -> "扫描发现"
            activity.detail.contains("手动操作") -> "手动操作"
            activity.detail.contains("下载收件箱") -> "下载收件箱"
            activity.action in manualActions -> "手动操作"
            else -> "FileMate"
        }

        private fun buildTodaySummary(events: List<TimelineEventUi>): DailyActivitySummary {
            val today = LocalDate.now(zoneId)
            val todayEvents = events.filter {
                Instant.ofEpochMilli(it.occurredAtMillis).atZone(zoneId).toLocalDate() == today
            }
            val added = todayEvents.count { it.action == "新增" }
            val modified = todayEvents.count { it.action == "修改" || it.action == "重命名" }
            val opened = todayEvents.count { it.action == "打开" }
            return DailyActivitySummary(
                total = todayEvents.size,
                added = added,
                modified = modified,
                opened = opened,
                organized = (todayEvents.size - added - modified - opened).coerceAtLeast(0),
            )
        }

        fun factory(repository: FileRepository) = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T = TimelineViewModel(repository) as T
        }
    }
}
