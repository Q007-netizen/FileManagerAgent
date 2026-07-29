package com.example.filemanageragent.domain.model

enum class ActivityQueryAction(val timelineActions: Set<String>) {
    NEW(setOf("新增")),
    MODIFIED(setOf("修改")),
    OPENED(setOf("打开")),
    FAVORITED(setOf("收藏")),
    UNFAVORITED(setOf("取消收藏")),
    PROCESSED(setOf("标记已处理")),
    RENAMED(setOf("重命名")),
    MOVED(setOf("移动")),
    TRASHED(setOf("移入回收站")),
    RESTORED(setOf("恢复")),
    PERMANENTLY_DELETED(setOf("永久删除")),
    ARCHIVE_PREVIEWED(setOf("解压预览")),
}

enum class ActivityQuerySource {
    QQ,
    DOWNLOADS,
    DOCUMENTS,
    AGENT,
    MANUAL,
    SCAN,
    FILEMATE,
}

data class LocalActivityQuery(
    val activityQueryPlanId: String,
    val keywords: List<String> = emptyList(),
    val actions: Set<ActivityQueryAction> = emptySet(),
    val sources: Set<ActivityQuerySource> = emptySet(),
    val categories: Set<FileQueryCategory> = emptySet(),
    val occurredAfterMillis: Long? = null,
    val occurredBeforeMillis: Long? = null,
    val sortDirection: FileQuerySortDirection = FileQuerySortDirection.DESC,
    val limit: Int = DEFAULT_LIMIT,
) {
    fun normalized(): LocalActivityQuery = copy(
        activityQueryPlanId = activityQueryPlanId.trim(),
        keywords = keywords
            .map(String::trim)
            .filter(String::isNotEmpty)
            .distinctBy { it.lowercase() }
            .take(8),
        occurredAfterMillis = occurredAfterMillis?.coerceAtLeast(0L),
        occurredBeforeMillis = occurredBeforeMillis?.coerceAtLeast(0L),
        limit = limit.coerceIn(1, MAX_LIMIT),
    )

    fun hasValidRange(): Boolean =
        occurredAfterMillis == null ||
            occurredBeforeMillis == null ||
            occurredAfterMillis <= occurredBeforeMillis

    companion object {
        const val DEFAULT_LIMIT = 20
        const val MAX_LIMIT = 30
    }
}
