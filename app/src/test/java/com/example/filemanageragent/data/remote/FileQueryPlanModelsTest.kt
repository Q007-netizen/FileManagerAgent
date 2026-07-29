package com.example.filemanageragent.data.remote

import com.example.filemanageragent.domain.model.FileQueryCategory
import com.example.filemanageragent.domain.model.FileQueryIntent
import com.example.filemanageragent.domain.model.FileQuerySortDirection
import com.example.filemanageragent.domain.model.FileQuerySortField
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class FileQueryPlanModelsTest {
    @Test
    fun clampsRemoteLimitBeforeLocalExecution() {
        val query = FileQueryPlanDto(
            queryPlanId = "plan-1",
            intent = FileQueryIntent.SEARCH,
            categories = listOf(FileQueryCategory.IMAGE),
            sortField = FileQuerySortField.MODIFIED_AT,
            sortDirection = FileQuerySortDirection.DESC,
            limit = 500,
            confidence = 0.95,
        ).toLocalFileQueryOrNull()

        assertEquals(50, requireNotNull(query).limit)
    }

    @Test
    fun rejectsInvalidRanges() {
        val query = FileQueryPlanDto(
            queryPlanId = "plan-2",
            intent = FileQueryIntent.SEARCH,
            modifiedAfterMillis = 200,
            modifiedBeforeMillis = 100,
            confidence = 0.95,
        ).toLocalFileQueryOrNull()

        assertNull(query)
    }

    @Test
    fun rejectsLowConfidencePlan() {
        val query = FileQueryPlanDto(
            queryPlanId = "plan-3",
            intent = FileQueryIntent.SEARCH,
            confidence = 0.2,
        ).toLocalFileQueryOrNull()

        assertNull(query)
    }
}
