package com.example.filemanageragent.domain.model

enum class FileQueryIntent {
    SEARCH,
    OPEN,
    RENAME,
    MOVE_TO_TRASH,
    TOGGLE_FAVORITE,
    ADD_TO_VIRTUAL_CATEGORY,
    REMOVE_FROM_VIRTUAL_CATEGORY,
}

enum class FileQueryCategory(val databaseValues: Set<String>) {
    DOCUMENT(setOf("文档", "PDF", "Word 文档", "Excel 表格", "PPT 演示", "文本文档")),
    PDF(setOf("PDF")),
    WORD(setOf("Word 文档")),
    EXCEL(setOf("Excel 表格")),
    PPT(setOf("PPT 演示")),
    TEXT(setOf("文本文档")),
    IMAGE(setOf("图片")),
    VIDEO(setOf("视频")),
    AUDIO(setOf("音频")),
    ARCHIVE(setOf("压缩包")),
    APK(setOf("安装包")),
    CODE(setOf("代码文件")),
    OTHER(setOf("其他")),
}

enum class FileQuerySource {
    QQ,
    DOWNLOADS,
    DOCUMENTS,
}

enum class FileQuerySortField {
    MODIFIED_AT,
    DISCOVERED_AT,
    SIZE,
    NAME,
}

enum class FileQuerySortDirection {
    ASC,
    DESC,
}

data class LocalFileQuery(
    val queryPlanId: String? = null,
    val intent: FileQueryIntent = FileQueryIntent.SEARCH,
    val keywords: List<String> = emptyList(),
    val categories: Set<FileQueryCategory> = emptySet(),
    val source: FileQuerySource? = null,
    val modifiedAfterMillis: Long? = null,
    val modifiedBeforeMillis: Long? = null,
    val minimumSizeBytes: Long? = null,
    val maximumSizeBytes: Long? = null,
    val favoriteOnly: Boolean = false,
    val sortField: FileQuerySortField = FileQuerySortField.MODIFIED_AT,
    val sortDirection: FileQuerySortDirection = FileQuerySortDirection.DESC,
    val limit: Int = DEFAULT_LIMIT,
) {
    fun normalized(): LocalFileQuery = copy(
        queryPlanId = queryPlanId?.trim()?.takeIf(String::isNotEmpty),
        keywords = keywords
            .asSequence()
            .map(String::trim)
            .filter(String::isNotEmpty)
            .distinctBy { it.lowercase() }
            .take(MAX_KEYWORDS)
            .map { it.take(MAX_KEYWORD_LENGTH) }
            .toList(),
        categories = categories.toSet(),
        modifiedAfterMillis = modifiedAfterMillis?.coerceAtLeast(0L),
        modifiedBeforeMillis = modifiedBeforeMillis?.coerceAtLeast(0L),
        minimumSizeBytes = minimumSizeBytes?.coerceAtLeast(0L),
        maximumSizeBytes = maximumSizeBytes?.coerceAtLeast(0L),
        limit = limit.coerceIn(1, MAX_LIMIT),
    )

    fun hasValidRanges(): Boolean =
        (modifiedAfterMillis == null ||
            modifiedBeforeMillis == null ||
            modifiedAfterMillis <= modifiedBeforeMillis) &&
            (minimumSizeBytes == null ||
                maximumSizeBytes == null ||
                minimumSizeBytes <= maximumSizeBytes)

    companion object {
        const val DEFAULT_LIMIT = 30
        const val MAX_LIMIT = 50
        private const val MAX_KEYWORDS = 8
        private const val MAX_KEYWORD_LENGTH = 100
    }
}

data class ParsedLocalFileQuery(
    val query: LocalFileQuery,
    val confidence: Double,
)
