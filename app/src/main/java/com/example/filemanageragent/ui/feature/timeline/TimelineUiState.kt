package com.example.filemanageragent.ui.feature.timeline

import com.example.filemanageragent.domain.model.IndexedFile

data class TimelineUiState(
    val selectedFilter: String = "全部",
    val filters: List<String> = listOf("全部", "新增", "修改", "打开", "整理记录"),
    val events: List<TimelineEventUi> = emptyList(),
    val summary: DailyActivitySummary = DailyActivitySummary(),
    val totalEventCount: Int = 0,
    val isLoading: Boolean = true,
)

data class TimelineEventUi(
    val id: Long,
    val occurredAtMillis: Long,
    val time: String,
    val day: String,
    val action: String,
    val fileName: String,
    val detail: String,
    val source: String,
    val isAgentOperation: Boolean,
    val file: IndexedFile?,
)

data class DailyActivitySummary(
    val total: Int = 0,
    val added: Int = 0,
    val modified: Int = 0,
    val opened: Int = 0,
    val organized: Int = 0,
)

data class TimelineAdvancedFilter(
    val timeRange: String = "全部时间",
    val fileType: String = "全部类型",
    val operationType: String = "全部操作",
    val source: String = "全部来源",
    val agentOnly: Boolean = false,
) {
    val isActive: Boolean
        get() = this != TimelineAdvancedFilter()
}
