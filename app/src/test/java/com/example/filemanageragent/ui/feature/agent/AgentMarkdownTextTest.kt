package com.example.filemanageragent.ui.feature.agent

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import org.junit.Assert.assertEquals
import org.junit.Test

class AgentMarkdownTextTest {

    @Test
    fun rendersDoubleAsterisksAsVisibleStrongEmphasis() {
        val color = Color(0xFF3478F6)
        val result = parseAgentEmphasis(
            source = "这是 **重点内容**，请注意。",
            emphasisColor = color,
        )

        assertEquals("这是 重点内容，请注意。", result.text)
        assertEquals(1, result.spanStyles.size)
        assertEquals(FontWeight.Bold, result.spanStyles.single().item.fontWeight)
        assertEquals(color, result.spanStyles.single().item.color)
    }

    @Test
    fun supportsEscapedAndFullWidthDoubleAsterisks() {
        val escaped = parseAgentEmphasis("""\*\*基本信息\*\*：内容""")
        val fullWidth = parseAgentEmphasis("＊＊项目经历＊＊：内容")
        val multiline = parseAgentEmphasis("**第一行\n第二行**")

        assertEquals("基本信息：内容", escaped.text)
        assertEquals(FontWeight.Bold, escaped.spanStyles.single().item.fontWeight)
        assertEquals("项目经历：内容", fullWidth.text)
        assertEquals(FontWeight.Bold, fullWidth.spanStyles.single().item.fontWeight)
        assertEquals("第一行\n第二行", multiline.text)
        assertEquals(FontWeight.Bold, multiline.spanStyles.single().item.fontWeight)
    }
}
