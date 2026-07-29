package com.example.filemanageragent.ui.feature.agent

import com.example.filemanageragent.domain.model.FileQueryCategory
import com.example.filemanageragent.domain.model.FileQuerySortDirection
import com.example.filemanageragent.domain.model.FileQuerySortField
import com.example.filemanageragent.domain.model.FileQuerySource
import java.time.Instant
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LocalFileQueryParserTest {
    private val zoneId = ZoneId.of("Asia/Shanghai")
    private val nowMillis = Instant.parse("2026-07-28T08:00:00Z").toEpochMilli()

    @Test
    fun parsesRecentFiveImagesAsCategoryQuery() {
        val result = LocalFileQueryParser.parse(
            input = "帮我找一下最近的五张图片",
            nowMillis = nowMillis,
            zoneId = zoneId,
        )

        assertNotNull(result)
        val query = requireNotNull(result).query
        assertEquals(setOf(FileQueryCategory.IMAGE), query.categories)
        assertEquals(5, query.limit)
        assertEquals(FileQuerySortField.MODIFIED_AT, query.sortField)
        assertEquals(FileQuerySortDirection.DESC, query.sortDirection)
        assertTrue(query.keywords.isEmpty())
    }

    @Test
    fun parsesPoliteRecentThreePdfQueryWithoutFillerKeywords() {
        val result = requireNotNull(
            LocalFileQueryParser.parse(
                input = "帮我查找一下最近三个PDF文件",
                nowMillis = nowMillis,
                zoneId = zoneId,
            )
        )

        assertEquals(setOf(FileQueryCategory.PDF), result.query.categories)
        assertEquals(3, result.query.limit)
        assertEquals(FileQuerySortField.MODIFIED_AT, result.query.sortField)
        assertEquals(FileQuerySortDirection.DESC, result.query.sortDirection)
        assertTrue(result.query.keywords.isEmpty())
    }

    @Test
    fun treatsVaguePdfCountAsFiveWithoutUsingItAsKeyword() {
        val result = requireNotNull(
            LocalFileQueryParser.parse(
                input = "查找一下最近的几个PDF文件",
                nowMillis = nowMillis,
                zoneId = zoneId,
            )
        )

        assertEquals(setOf(FileQueryCategory.PDF), result.query.categories)
        assertEquals(5, result.query.limit)
        assertTrue(result.query.keywords.isEmpty())
    }

    @Test
    fun recognizesImplicitSingleFileRenameContinuation() {
        assertTrue(
            LocalFileIntentDetector.isImplicitSingleFileContinuation(
                "重命名成我的PDF.pdf"
            )
        )
        assertTrue(LocalFileIntentDetector.isMutatingOperation("重命名成我的PDF.pdf"))
        assertTrue(!LocalFileIntentDetector.isMutatingOperation("查找收藏的PDF"))
    }

    @Test
    fun resolvesOrdinalReferencesAgainstPreviousResults() {
        val renameSecondFile = "把第二个文件的名称改成我的简历"
        val second = requireNotNull(
            LocalFileIntentDetector.previousFileReference(
                renameSecondFile
            )
        )
        val last = requireNotNull(
            LocalFileIntentDetector.previousFileReference(
                "把最后一个文件删除"
            )
        )
        val penultimate = requireNotNull(
            LocalFileIntentDetector.previousFileReference(
                "收藏倒数第二个文件"
            )
        )

        assertEquals(1, second.zeroBasedIndex(totalFiles = 4))
        assertEquals(3, last.zeroBasedIndex(totalFiles = 4))
        assertEquals(2, penultimate.zeroBasedIndex(totalFiles = 4))
        assertTrue(LocalFileIntentDetector.shouldProvideCandidates(renameSecondFile))
        assertTrue(LocalFileIntentDetector.isMutatingOperation(renameSecondFile))
    }

    @Test
    fun preservesOriginalExtensionWhenAgentRenameOmitsIt() {
        assertEquals(
            "我的简历.pdf",
            resolveAgentRenameName(
                requestedName = "我的简历",
                originalName = "PDF (1).pdf",
            )
        )
        assertEquals(
            "我的简历.docx",
            resolveAgentRenameName(
                requestedName = "我的简历.docx",
                originalName = "旧简历.pdf",
            )
        )
    }

    @Test
    fun parsesYesterdayQqPdfQuery() {
        val result = requireNotNull(
            LocalFileQueryParser.parse(
                input = "找出昨天从QQ下载的三个PDF",
                nowMillis = nowMillis,
                zoneId = zoneId,
            )
        )

        assertEquals(setOf(FileQueryCategory.PDF), result.query.categories)
        assertEquals(FileQuerySource.QQ, result.query.source)
        assertEquals(3, result.query.limit)
        assertNotNull(result.query.modifiedAfterMillis)
        assertNotNull(result.query.modifiedBeforeMillis)
        assertTrue(result.query.modifiedAfterMillis!! < result.query.modifiedBeforeMillis!!)
    }

    @Test
    fun parsesLargeVideoSizeFilter() {
        val result = requireNotNull(
            LocalFileQueryParser.parse(
                input = "查找超过100MB的视频",
                nowMillis = nowMillis,
                zoneId = zoneId,
            )
        )

        assertEquals(setOf(FileQueryCategory.VIDEO), result.query.categories)
        assertEquals(100L * 1024L * 1024L, result.query.minimumSizeBytes)
        assertNull(result.query.maximumSizeBytes)
    }

    @Test
    fun parsesTwoZeroByteImagesAsExactSizeOperation() {
        val result = requireNotNull(
            LocalFileQueryParser.parse(
                input = "将两个0B的图片删除",
                nowMillis = nowMillis,
                zoneId = zoneId,
            )
        )

        assertEquals(setOf(FileQueryCategory.IMAGE), result.query.categories)
        assertEquals(2, result.query.limit)
        assertEquals(0L, result.query.minimumSizeBytes)
        assertEquals(0L, result.query.maximumSizeBytes)
        assertTrue(result.query.keywords.isEmpty())
        assertTrue(LocalFileQueryParser.hasExplicitExactSize("将两个0B的图片删除"))
        assertTrue(LocalFileIntentDetector.referencesPreviousFiles("把这两个图片删除"))
    }

    @Test
    fun keepsKeywordFallbackForNamedFiles() {
        val result = requireNotNull(
            LocalFileQueryParser.parse(
                input = "查找我的简历",
                nowMillis = nowMillis,
                zoneId = zoneId,
            )
        )

        assertEquals(listOf("简历"), result.query.keywords)
        assertTrue(result.confidence < 0.8)
    }

    @Test
    fun ignoresOrdinaryConversation() {
        assertNull(
            LocalFileQueryParser.parse(
                input = "你好，今天过得怎么样",
                nowMillis = nowMillis,
                zoneId = zoneId,
            )
        )
    }
}
