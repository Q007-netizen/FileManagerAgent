package com.example.filemanageragent.ui.feature.agent

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle

@Composable
internal fun AgentMarkdownText(
    text: String,
    modifier: Modifier = Modifier,
) {
    val emphasisColor = MaterialTheme.colorScheme.primary
    val renderedText = remember(text, emphasisColor) {
        parseAgentEmphasis(
            source = text,
            emphasisColor = emphasisColor,
        )
    }
    Text(
        text = renderedText,
        modifier = modifier,
        style = MaterialTheme.typography.bodyMedium,
    )
}

/**
 * Renders the lightweight emphasis syntax used by Agent answers without
 * introducing a WebView or a full Markdown dependency into the chat list.
 */
internal fun parseAgentEmphasis(
    source: String,
    emphasisColor: Color = Color.Unspecified,
): AnnotatedString = buildAnnotatedString {
    val normalizedSource = normalizeAgentMarkdown(source)
    var index = 0
    while (index < normalizedSource.length) {
        when {
            normalizedSource.startsWith("**", index) -> {
                val closing = findClosingMarker(normalizedSource, "**", index + 2)
                if (closing == -1) {
                    append("**")
                    index += 2
                } else {
                    withStyle(
                        SpanStyle(
                            color = emphasisColor,
                            fontWeight = FontWeight.Bold,
                        )
                    ) {
                        append(normalizedSource.substring(index + 2, closing))
                    }
                    index = closing + 2
                }
            }

            normalizedSource[index] == '*' -> {
                val closing = findClosingMarker(normalizedSource, "*", index + 1)
                if (closing == -1) {
                    append('*')
                    index++
                } else {
                    withStyle(
                        SpanStyle(
                            fontWeight = FontWeight.Medium,
                            fontStyle = FontStyle.Italic,
                        )
                    ) {
                        append(normalizedSource.substring(index + 1, closing))
                    }
                    index = closing + 1
                }
            }

            else -> {
                append(normalizedSource[index])
                index++
            }
        }
    }
}

/**
 * DeepSeek may escape Markdown markers inside JSON or occasionally emit
 * full-width asterisks. Normalize those equivalent forms before styling so
 * users never see raw emphasis markers in assistant bubbles.
 */
private fun normalizeAgentMarkdown(source: String): String = source
    .replace("""\*\*""", "**")
    .replace("＊＊", "**")
    .replace("﹡﹡", "**")
    .replace("\u200B", "")
    .replace("\uFEFF", "")

private fun findClosingMarker(
    source: String,
    marker: String,
    contentStart: Int,
): Int {
    val closing = source.indexOf(marker, contentStart)
    return closing.takeIf { it > contentStart } ?: -1
}
