package com.example.filemanageragent.ui.feature.agent

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LocalFileIntentDetectorTest {
    @Test
    fun ordinaryConversationDoesNotProvideLocalCandidates() {
        assertFalse(LocalFileIntentDetector.shouldProvideCandidates("你好"))
        assertFalse(LocalFileIntentDetector.shouldProvideCandidates("你能做什么"))
        assertFalse(LocalFileIntentDetector.shouldProvideCandidates("什么是 PDF"))
        assertFalse(LocalFileIntentDetector.shouldProvideCandidates("总结这个附件"))
        assertFalse(LocalFileIntentDetector.shouldProvideCandidates("给我生成一个 Java 的入门代码"))
        assertFalse(LocalFileIntentDetector.shouldProvideCandidates("帮我写一段 Python 示例代码"))
        assertFalse(LocalFileIntentDetector.shouldProvideCandidates("提供一个 Word 简历模板"))
    }

    @Test
    fun explicitFileRequestsProvideCandidates() {
        assertTrue(LocalFileIntentDetector.shouldProvideCandidates("查找我的简历"))
        assertTrue(LocalFileIntentDetector.shouldProvideCandidates("帮我删除简历文件"))
        assertTrue(LocalFileIntentDetector.shouldProvideCandidates("收藏这些文件"))
        assertTrue(LocalFileIntentDetector.shouldProvideCandidates("最近下载的 PDF"))
        assertTrue(LocalFileIntentDetector.shouldProvideCandidates("项目压缩包"))
        assertTrue(LocalFileIntentDetector.shouldProvideCandidates("查找手机里的 Java 代码文件"))
    }

    @Test
    fun extractsOnlyTheSearchSubject() {
        assertEquals("简历", LocalFileIntentDetector.extractSearchKeyword("帮我删除简历的文件"))
        assertEquals("简历", LocalFileIntentDetector.extractSearchKeyword("查找我的简历"))
        assertEquals("PDF", LocalFileIntentDetector.extractSearchKeyword("找一下 PDF 文件"))
    }

    @Test
    fun detectsReferencesToPreviousResults() {
        assertTrue(LocalFileIntentDetector.referencesPreviousFiles("把这些文件收藏起来"))
        assertTrue(LocalFileIntentDetector.referencesPreviousFiles("删除刚才找到的文件"))
        assertFalse(LocalFileIntentDetector.referencesPreviousFiles("查找简历"))
    }
}
