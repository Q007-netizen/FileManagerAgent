package com.example.filemanageragent.data.remote

import com.example.filemanageragent.domain.model.ActivityQueryAction
import com.example.filemanageragent.domain.model.ActivityQuerySource
import com.example.filemanageragent.domain.model.FileQueryCategory
import com.example.filemanageragent.domain.model.FileQuerySortDirection
import com.example.filemanageragent.domain.model.LocalActivityQuery

data class ActivityQueryPlanDto(
    val activityQueryPlanId: String? = null,
    val keywords: List<String>? = null,
    val actions: List<ActivityQueryAction>? = null,
    val sources: List<ActivityQuerySource>? = null,
    val categories: List<FileQueryCategory>? = null,
    val occurredAfterMillis: Long? = null,
    val occurredBeforeMillis: Long? = null,
    val sortDirection: FileQuerySortDirection? = null,
    val limit: Int? = null,
    val confidence: Double? = null,
)

fun ActivityQueryPlanDto.toLocalActivityQueryOrNull(): LocalActivityQuery? {
    val planId = activityQueryPlanId?.trim()?.takeIf(String::isNotEmpty) ?: return null
    val acceptedConfidence = confidence ?: return null
    if (acceptedConfidence !in MIN_ACCEPTED_CONFIDENCE..1.0) return null

    return LocalActivityQuery(
        activityQueryPlanId = planId,
        keywords = keywords.orEmpty(),
        actions = actions.orEmpty().toSet(),
        sources = sources.orEmpty().toSet(),
        categories = categories.orEmpty().toSet(),
        occurredAfterMillis = occurredAfterMillis,
        occurredBeforeMillis = occurredBeforeMillis,
        sortDirection = sortDirection ?: FileQuerySortDirection.DESC,
        limit = limit ?: LocalActivityQuery.DEFAULT_LIMIT,
    ).normalized().takeIf(LocalActivityQuery::hasValidRange)
}

private const val MIN_ACCEPTED_CONFIDENCE = 0.5
