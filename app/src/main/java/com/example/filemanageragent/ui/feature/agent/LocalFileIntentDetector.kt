package com.example.filemanageragent.ui.feature.agent

internal data class PreviousFileReference(
    val position: Int,
    val fromEnd: Boolean = false,
) {
    fun zeroBasedIndex(totalFiles: Int): Int =
        if (fromEnd) totalFiles - position else position - 1
}

/**
 * Keeps ordinary conversation separate from local file access.
 *
 * This detector is deliberately conservative: when a message does not clearly
 * refer to a local file or file operation, no local metadata leaves the device.
 */
internal object LocalFileIntentDetector {
    private val actionTerms = listOf(
        "移入回收站",
        "取消收藏",
        "重命名",
        "改成",
        "改为",
        "找一下",
        "查找",
        "搜索",
        "找出",
        "打开",
        "预览",
        "收藏",
        "改名",
        "删除",
        "移动",
        "移到",
        "移至",
        "放到",
        "放进",
        "放在",
        "加入",
        "添加",
        "归类",
        "分类",
        "整理",
        "定位",
        "分享",
    )

    private val concreteFileTerms = listOf(
        "简历",
        "pdf",
        "word",
        "doc",
        "docx",
        "excel",
        "xls",
        "xlsx",
        "ppt",
        "pptx",
        "图片",
        "照片",
        "视频",
        "音频",
        "安装包",
        "apk",
        "压缩包",
        "zip",
        "rar",
        "日志",
        "代码",
    )

    private val genericFileTerms = listOf(
        "文件",
        "文档",
        "目录",
        "文件夹",
        "这些",
        "那些",
        "刚才",
        "上述",
        "上面的",
        "它们",
    )

    private val generalQuestionTerms = listOf(
        "是什么",
        "什么是",
        "为什么",
        "介绍一下",
        "解释一下",
    )

    private val contentCreationTerms = listOf(
        "生成",
        "编写",
        "帮我写",
        "写一个",
        "写一份",
        "写一段",
        "给我一个",
        "给我一份",
        "给我一段",
        "提供一个",
        "提供一份",
        "示例",
        "教程",
        "入门代码",
        "怎么写",
        "如何写",
    )

    private val existingFileAccessTerms = listOf(
        "移入回收站",
        "取消收藏",
        "重命名",
        "找一下",
        "查找",
        "搜索",
        "找出",
        "打开",
        "预览",
        "收藏",
        "改名",
        "删除",
        "移动",
        "移到",
        "移至",
        "放到",
        "放进",
        "归类",
        "定位",
        "分享",
    )

    private val destinationMarkers = listOf(
        "重命名成",
        "重命名为",
        "改名成",
        "改名为",
        "命名为",
        "改成",
        "改为",
        "移动到",
        "移到",
        "移至",
        "放到",
        "放进",
        "放在",
        "添加到",
        "加入",
        "归类到",
    )

    private val removablePhrases = listOf(
        "移入回收站",
        "取消收藏",
        "请帮我",
        "麻烦帮我",
        "重命名",
        "找一下",
        "查找",
        "搜索",
        "找出",
        "帮我",
        "打开",
        "预览",
        "收藏",
        "改名",
        "删除",
        "移动",
        "整理",
        "定位",
        "分享",
        "这些",
        "那些",
        "刚才的",
        "上述",
        "上面的",
        "最近下载的",
        "最近下载",
        "下载的",
        "全部",
        "所有",
    ).sortedByDescending(String::length)

    fun shouldProvideCandidates(input: String): Boolean {
        val normalized = input.trim().lowercase()
        if (normalized.isBlank()) return false

        val hasAction = actionTerms.any(normalized::contains)
        val hasConcreteFile = concreteFileTerms.any(normalized::contains)
        val hasGenericReference = genericFileTerms.any(normalized::contains)
        val asksForLocation = ("在哪" in normalized || "哪里" in normalized) &&
            (hasConcreteFile || hasGenericReference)
        val isGeneralQuestion = generalQuestionTerms.any(normalized::contains)
        val createsContent = contentCreationTerms.any(normalized::contains)
        val accessesExistingFile = existingFileAccessTerms.any(normalized::contains) ||
            referencesPreviousFiles(normalized)

        // “给我生成 Java 入门代码”中的“代码”是回答内容，而不是手机里的代码文件。
        // 只有同时明确要求查找或操作已有文件时，才让这类请求进入本地文件查询阶段。
        if (createsContent && !accessesExistingFile && !asksForLocation) {
            return false
        }

        return asksForLocation ||
            (hasAction && (hasConcreteFile || hasGenericReference)) ||
            (hasConcreteFile && !isGeneralQuestion)
    }

    fun referencesPreviousFiles(input: String): Boolean {
        val normalized = input.trim()
        return listOf(
            "这些文件",
            "那些文件",
            "这些图片",
            "那些图片",
            "这几个",
            "那几个",
            "这两",
            "那两",
            "这几张",
            "那几张",
            "刚才的文件",
            "刚才找到的",
            "刚才的图片",
            "上述文件",
            "上面的文件",
            "上面的图片",
            "其中的",
            "前面找到的",
            "它们",
        ).any(normalized::contains)
    }

    fun previousFileReference(input: String): PreviousFileReference? {
        val normalized = input.trim()
        if (listOf(
                "最后一个",
                "最后一份",
                "最后一张",
                "最后一个文件",
                "最后一份文件",
                "最后一张图片",
            ).any(normalized::contains)
        ) {
            return PreviousFileReference(position = 1, fromEnd = true)
        }

        REVERSE_ORDINAL_PATTERN.find(normalized)?.groupValues?.getOrNull(1)
            ?.let(::parseOrdinalNumber)
            ?.takeIf { it > 0 }
            ?.let { return PreviousFileReference(position = it, fromEnd = true) }

        ORDINAL_PATTERN.find(normalized)?.groupValues?.getOrNull(1)
            ?.let(::parseOrdinalNumber)
            ?.takeIf { it > 0 }
            ?.let { return PreviousFileReference(position = it) }

        return null
    }

    fun isImplicitSingleFileContinuation(input: String): Boolean {
        val normalized = input.trim()
        return listOf(
            "重命名成",
            "重命名为",
            "改名成",
            "改名为",
            "改成",
            "改为",
        ).any(normalized::startsWith)
    }

    fun isMutatingOperation(input: String): Boolean {
        val normalized = input.trim()
        val favoriteMutation =
            "取消收藏" in normalized ||
                (
                    "收藏" in normalized &&
                        "收藏的" !in normalized &&
                        "已收藏" !in normalized
                    )
        return favoriteMutation || listOf(
            "删除",
            "移入回收站",
            "重命名",
            "改名",
            "改成",
            "改为",
            "移动",
            "移到",
            "移至",
            "加入",
            "添加到",
            "归类",
        ).any(normalized::contains)
    }

    fun extractSearchKeyword(input: String): String {
        var keyword = input.trim()
        destinationMarkers
            .map(keyword::indexOf)
            .filter { it > 0 }
            .minOrNull()
            ?.let { keyword = keyword.substring(0, it) }

        removablePhrases.forEach { phrase ->
            keyword = keyword.replace(phrase, "", ignoreCase = true)
        }

        keyword = keyword
            .replace(Regex("""^[把将请\s]+"""), "")
            .replace(Regex("""^(我的|手机里的|本地的)"""), "")
            .replace(Regex("""(的)?(文件|文档)$"""), "")
            .replace(Regex("""[，。！？?、；;：“”"'（）()\[\]]"""), " ")
            .trim()
            .trimEnd('的')
            .trim()

        return keyword.takeUnless {
            it.equals("文件", ignoreCase = true) ||
                it.equals("文档", ignoreCase = true) ||
                it.equals("全部", ignoreCase = true)
        }.orEmpty()
    }

    private fun parseOrdinalNumber(value: String): Int? {
        value.toIntOrNull()?.let { return it }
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

    private val REVERSE_ORDINAL_PATTERN =
        Regex("""倒数第\s*([0-9一二两三四五六七八九十]{1,3})\s*(?:个|份|张|部|首|条|项)""")
    private val ORDINAL_PATTERN =
        Regex("""第\s*([0-9一二两三四五六七八九十]{1,3})\s*(?:个|份|张|部|首|条|项)""")
}
