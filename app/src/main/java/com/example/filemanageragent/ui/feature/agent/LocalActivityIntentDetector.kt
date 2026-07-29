package com.example.filemanageragent.ui.feature.agent

/**
 * 只识别明确涉及文件活动历史的请求，避免把普通“最近文件”查询误判成时间线查询。
 */
internal object LocalActivityIntentDetector {

    private val explicitTimelineTerms = listOf(
        "时间线",
        "活动记录",
        "操作记录",
        "使用记录",
        "文件记录",
        "历史操作",
    )

    private val historicalActionTerms = listOf(
        "打开过",
        "最近打开",
        "刚刚打开",
        "新增过",
        "最近新增",
        "修改过",
        "最近修改",
        "收藏过",
        "取消收藏过",
        "移动过",
        "重命名过",
        "删除过",
        "移入回收站",
        "恢复过",
        "处理过",
        "预览过",
    )

    private val timeTerms = listOf(
        "今天",
        "昨天",
        "前天",
        "本周",
        "上周",
        "最近",
        "刚才",
        "刚刚",
    )

    fun shouldQueryActivities(input: String): Boolean {
        val normalized = input.trim().lowercase()
        if (normalized.isBlank()) return false
        if (explicitTimelineTerms.any(normalized::contains)) return true
        if (historicalActionTerms.any(normalized::contains)) return true

        val asksPastAction = listOf(
            "打开",
            "新增",
            "修改",
            "收藏",
            "移动",
            "重命名",
            "删除",
            "恢复",
        ).any(normalized::contains)
        return asksPastAction &&
            timeTerms.any(normalized::contains) &&
            ("哪些" in normalized || "哪个" in normalized || "几个" in normalized || "文件" in normalized)
    }
}
