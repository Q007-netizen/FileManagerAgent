package com.example.filemanageragent.ui.feature.agent

import com.example.filemanageragent.domain.model.FileQueryCategory
import com.example.filemanageragent.domain.model.FileQueryIntent
import com.example.filemanageragent.domain.model.FileQuerySortDirection
import com.example.filemanageragent.domain.model.FileQuerySortField
import com.example.filemanageragent.domain.model.FileQuerySource
import com.example.filemanageragent.domain.model.LocalFileQuery
import com.example.filemanageragent.domain.model.ParsedLocalFileQuery
import java.time.Instant
import java.time.ZoneId
import java.time.temporal.ChronoUnit

internal object LocalFileQueryParser {
    private val categoryAliases = linkedMapOf(
        FileQueryCategory.PDF to listOf("pdf"),
        FileQueryCategory.WORD to listOf("word", "docx", "doc"),
        FileQueryCategory.EXCEL to listOf("excel", "xlsx", "xls", "表格"),
        FileQueryCategory.PPT to listOf("powerpoint", "pptx", "ppt", "演示文稿"),
        FileQueryCategory.IMAGE to listOf("图片", "照片", "相片", "截图"),
        FileQueryCategory.VIDEO to listOf("视频", "录像"),
        FileQueryCategory.AUDIO to listOf("音频", "音乐", "录音"),
        FileQueryCategory.ARCHIVE to listOf("压缩包", "压缩文件", "zip", "rar", "7z"),
        FileQueryCategory.APK to listOf("安装包", "apk"),
        FileQueryCategory.CODE to listOf("代码文件", "源码"),
        FileQueryCategory.TEXT to listOf("文本文件", "txt", "日志文件"),
        FileQueryCategory.DOCUMENT to listOf("文档", "文件资料"),
    )

    private val removableTerms = listOf(
        "请帮我查找一下",
        "帮我查找一下",
        "请帮我查一下",
        "帮我搜索一下",
        "帮我查找",
        "帮我找一下",
        "帮我查一下",
        "请帮我查找",
        "请帮我找",
        "查找一下",
        "搜索一下",
        "查一下",
        "查找",
        "搜索",
        "找出",
        "找一下",
        "打开",
        "预览",
        "删除",
        "移入回收站",
        "重命名",
        "改名",
        "取消收藏",
        "收藏",
        "加入",
        "添加到",
        "放到",
        "放入",
        "最近下载的",
        "最近下载",
        "最近修改的",
        "最近修改",
        "最近的",
        "最新的",
        "最近",
        "最新",
        "今天",
        "昨天",
        "前天",
        "本周",
        "这周",
        "最近一周",
        "最近七天",
        "最近一个月",
        "最近30天",
        "最大的",
        "最小的",
        "最大",
        "最小",
        "来自QQ的",
        "从QQ下载的",
        "QQ下载的",
        "QQ里的",
        "下载目录里的",
        "文档目录里的",
        "收藏的",
        "我的",
    ).sortedByDescending(String::length)

    fun parse(
        input: String,
        nowMillis: Long = System.currentTimeMillis(),
        zoneId: ZoneId = ZoneId.systemDefault(),
    ): ParsedLocalFileQuery? {
        if (!LocalFileIntentDetector.shouldProvideCandidates(input)) return null

        val normalized = input.trim().lowercase()
        val categories = categoryAliases
            .filterValues { aliases -> aliases.any(normalized::contains) }
            .keys
            .toSet()
            .let(::removeRedundantDocumentCategory)
        val source = when {
            "qq" in normalized -> FileQuerySource.QQ
            "download" in normalized || "下载目录" in normalized -> FileQuerySource.DOWNLOADS
            "documents" in normalized || "文档目录" in normalized -> FileQuerySource.DOCUMENTS
            else -> null
        }
        val intent = detectIntent(normalized)
        val timeRange = detectTimeRange(normalized, nowMillis, zoneId)
        val sizeRange = detectSizeRange(normalized)
        val sort = detectSort(normalized)
        val limit = detectLimit(normalized) ?: LocalFileQuery.DEFAULT_LIMIT
        val favoriteOnly = "收藏的" in normalized || "已收藏" in normalized
        val keyword = extractKeyword(normalized)

        val hasStructuredCondition =
            categories.isNotEmpty() ||
                source != null ||
                timeRange.first != null ||
                timeRange.second != null ||
                sizeRange.first != null ||
                sizeRange.second != null ||
                favoriteOnly ||
                sort.first != FileQuerySortField.MODIFIED_AT ||
                limit != LocalFileQuery.DEFAULT_LIMIT

        val query = LocalFileQuery(
            intent = intent,
            keywords = keyword.takeIf(String::isNotBlank)?.let(::listOf).orEmpty(),
            categories = categories,
            source = source,
            modifiedAfterMillis = timeRange.first,
            modifiedBeforeMillis = timeRange.second,
            minimumSizeBytes = sizeRange.first,
            maximumSizeBytes = sizeRange.second,
            favoriteOnly = favoriteOnly,
            sortField = sort.first,
            sortDirection = sort.second,
            limit = limit,
        ).normalized()

        if (query.keywords.isEmpty() && !hasStructuredCondition) return null
        return ParsedLocalFileQuery(
            query = query,
            confidence = if (hasStructuredCondition) 0.92 else 0.62,
        )
    }

    private fun detectIntent(input: String): FileQueryIntent = when {
        "删除" in input || "移入回收站" in input -> FileQueryIntent.MOVE_TO_TRASH
        "重命名" in input || "改名" in input -> FileQueryIntent.RENAME
        "取消收藏" in input || "收藏" in input -> FileQueryIntent.TOGGLE_FAVORITE
        ("加入" in input || "添加到" in input || "放到" in input || "放入" in input) &&
            "分类" in input -> FileQueryIntent.ADD_TO_VIRTUAL_CATEGORY
        "打开" in input || "预览" in input -> FileQueryIntent.OPEN
        else -> FileQueryIntent.SEARCH
    }

    private fun detectSort(input: String): Pair<FileQuerySortField, FileQuerySortDirection> =
        when {
            "最大" in input || "大文件" in input ->
                FileQuerySortField.SIZE to FileQuerySortDirection.DESC
            "最小" in input ->
                FileQuerySortField.SIZE to FileQuerySortDirection.ASC
            "最早" in input || "最旧" in input ->
                FileQuerySortField.MODIFIED_AT to FileQuerySortDirection.ASC
            else -> FileQuerySortField.MODIFIED_AT to FileQuerySortDirection.DESC
        }

    private fun detectTimeRange(
        input: String,
        nowMillis: Long,
        zoneId: ZoneId,
    ): Pair<Long?, Long?> {
        val now = Instant.ofEpochMilli(nowMillis)
        val todayStart = now.atZone(zoneId).toLocalDate().atStartOfDay(zoneId).toInstant()
        return when {
            "前天" in input -> todayStart.minus(2, ChronoUnit.DAYS).toEpochMilli() to
                todayStart.minus(1, ChronoUnit.DAYS).toEpochMilli()
            "昨天" in input -> todayStart.minus(1, ChronoUnit.DAYS).toEpochMilli() to
                todayStart.toEpochMilli()
            "今天" in input -> todayStart.toEpochMilli() to null
            "最近一周" in input || "最近七天" in input || "近一周" in input ->
                now.minus(7, ChronoUnit.DAYS).toEpochMilli() to null
            "最近一个月" in input || "最近30天" in input || "近一个月" in input ->
                now.minus(30, ChronoUnit.DAYS).toEpochMilli() to null
            else -> null to null
        }
    }

    private fun detectSizeRange(input: String): Pair<Long?, Long?> {
        SIZE_PATTERN.find(input)?.let { match ->
            val bytes = sizeToBytes(
                value = match.groupValues[2],
                unit = match.groupValues[3],
            ) ?: return null to null
            return when (match.groupValues[1]) {
                "小于", "低于", "不超过" -> null to bytes
                else -> bytes to null
            }
        }

        val exactMatch = EXACT_SIZE_PATTERN.find(input) ?: return null to null
        val bytes = sizeToBytes(
            value = exactMatch.groupValues[1],
            unit = exactMatch.groupValues[2],
        ) ?: return null to null
        return bytes to bytes
    }

    fun hasExplicitExactSize(input: String): Boolean =
        EXACT_SIZE_PATTERN.containsMatchIn(input.lowercase()) &&
            !SIZE_PATTERN.containsMatchIn(input.lowercase())

    private fun detectLimit(input: String): Int? {
        ARABIC_COUNT_PATTERN.find(input)?.groupValues?.getOrNull(1)?.toIntOrNull()?.let {
            return it.coerceIn(1, LocalFileQuery.MAX_LIMIT)
        }
        CHINESE_COUNT_PATTERN.find(input)?.groupValues?.getOrNull(1)?.let(::chineseNumber)?.let {
            return it.coerceIn(1, LocalFileQuery.MAX_LIMIT)
        }
        if (VAGUE_COUNT_PATTERN.containsMatchIn(input)) {
            return DEFAULT_VAGUE_LIMIT
        }
        return null
    }

    private fun extractKeyword(input: String): String {
        var keyword = LocalFileIntentDetector.extractSearchKeyword(input)
        removableTerms.forEach { keyword = keyword.replace(it, "", ignoreCase = true) }
        categoryAliases.values.flatten().sortedByDescending(String::length).forEach {
            keyword = keyword.replace(it, "", ignoreCase = true)
        }
        keyword = keyword
            .replace(SIZE_PATTERN, "")
            .replace(EXACT_SIZE_PATTERN, "")
            .replace(ARABIC_COUNT_PATTERN, "")
            .replace(CHINESE_COUNT_PATTERN, "")
            .replace(VAGUE_COUNT_PATTERN, "")
            .replace(Regex("""\b(downloads?|documents?)\b""", RegexOption.IGNORE_CASE), "")
            .replace(Regex("""\bqq\b""", RegexOption.IGNORE_CASE), "")
        genericQueryTerms.forEach { term ->
            keyword = keyword.replace(term, "", ignoreCase = true)
        }
        keyword = keyword
            .replace(Regex("""[的个份张部首条项\s]+"""), " ")
            .trim()
        return keyword
    }

    private fun removeRedundantDocumentCategory(
        categories: Set<FileQueryCategory>,
    ): Set<FileQueryCategory> =
        if (categories.size > 1) categories - FileQueryCategory.DOCUMENT else categories

    private fun chineseNumber(value: String): Int? {
        val digits = mapOf(
            '一' to 1,
            '二' to 2,
            '两' to 2,
            '三' to 3,
            '四' to 4,
            '五' to 5,
            '六' to 6,
            '七' to 7,
            '八' to 8,
            '九' to 9,
        )
        if (value == "十") return 10
        if ('十' in value) {
            val parts = value.split('十')
            val tens = parts.firstOrNull()?.firstOrNull()?.let(digits::get) ?: 1
            val units = parts.getOrNull(1)?.firstOrNull()?.let(digits::get) ?: 0
            return tens * 10 + units
        }
        return value.singleOrNull()?.let(digits::get)
    }

    private fun sizeToBytes(value: String, unit: String): Long? {
        val numericValue = value.toDoubleOrNull() ?: return null
        val multiplier = when (unit.lowercase()) {
            "b" -> 1L
            "kb" -> 1024L
            "mb" -> 1024L * 1024L
            "gb" -> 1024L * 1024L * 1024L
            else -> return null
        }
        return (numericValue * multiplier).toLong().coerceAtLeast(0L)
    }

    private val ARABIC_COUNT_PATTERN =
        Regex("""(\d{1,3})\s*(?:个|份|张|部|首|条|项)""", RegexOption.IGNORE_CASE)
    private val CHINESE_COUNT_PATTERN =
        Regex("""([一二两三四五六七八九十]{1,3})\s*(?:个|份|张|部|首|条|项)""")
    private val VAGUE_COUNT_PATTERN =
        Regex("""(?:几个|几份|几张|几部|几首|几条|几项|一些|若干)""")
    private val SIZE_PATTERN =
        Regex("""(不小于|不超过|大于|超过|至少|小于|低于)\s*(\d+(?:\.\d+)?)\s*(gb|mb|kb|b)(?![a-z])""", RegexOption.IGNORE_CASE)
    private val EXACT_SIZE_PATTERN =
        Regex("""(?<![\d.])(\d+(?:\.\d+)?)\s*(gb|mb|kb|b)(?![a-z])""", RegexOption.IGNORE_CASE)
    private val genericQueryTerms = listOf(
        "麻烦",
        "请",
        "帮我",
        "一下",
        "文件",
        "文档",
    ).sortedByDescending(String::length)
    private const val DEFAULT_VAGUE_LIMIT = 5
}
