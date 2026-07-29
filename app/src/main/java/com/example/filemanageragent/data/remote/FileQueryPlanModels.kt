package com.example.filemanageragent.data.remote

import com.example.filemanageragent.domain.model.FileQueryCategory
import com.example.filemanageragent.domain.model.FileQueryIntent
import com.example.filemanageragent.domain.model.FileQuerySortDirection
import com.example.filemanageragent.domain.model.FileQuerySortField
import com.example.filemanageragent.domain.model.FileQuerySource
import com.example.filemanageragent.domain.model.LocalFileQuery

data class FileQueryPlanRequest(
    val clientRequestId: String,
    val content: String,
    val locale: String,
    val timezone: String,
    val clientNow: String,
)

data class FileQueryPlanDto(
    val queryPlanId: String? = null,
    val intent: FileQueryIntent? = null,
    val keywords: List<String>? = null,
    val categories: List<FileQueryCategory>? = null,
    val source: FileQuerySource? = null,
    val modifiedAfterMillis: Long? = null,
    val modifiedBeforeMillis: Long? = null,
    val minimumSizeBytes: Long? = null,
    val maximumSizeBytes: Long? = null,
    val favoriteOnly: Boolean? = null,
    val sortField: FileQuerySortField? = null,
    val sortDirection: FileQuerySortDirection? = null,
    val limit: Int? = null,
    val confidence: Double? = null,
)

fun FileQueryPlanDto.toLocalFileQueryOrNull(): LocalFileQuery? {
    val resolvedPlanId = queryPlanId?.trim()?.takeIf(String::isNotEmpty) ?: return null
    val resolvedIntent = intent ?: return null
    val resolvedSortField = sortField ?: return null
    val resolvedSortDirection = sortDirection ?: return null
    val resolvedConfidence = confidence ?: return null
    val query = LocalFileQuery(
        queryPlanId = resolvedPlanId,
        intent = resolvedIntent,
        keywords = keywords.orEmpty(),
        categories = categories.orEmpty().toSet(),
        source = source,
        modifiedAfterMillis = modifiedAfterMillis,
        modifiedBeforeMillis = modifiedBeforeMillis,
        minimumSizeBytes = minimumSizeBytes,
        maximumSizeBytes = maximumSizeBytes,
        favoriteOnly = favoriteOnly ?: false,
        sortField = resolvedSortField,
        sortDirection = resolvedSortDirection,
        limit = limit ?: LocalFileQuery.DEFAULT_LIMIT,
    ).normalized()
    return query.takeIf {
        resolvedConfidence in MIN_ACCEPTED_CONFIDENCE..1.0 &&
            it.hasValidRanges()
    }
}

private const val MIN_ACCEPTED_CONFIDENCE = 0.5
