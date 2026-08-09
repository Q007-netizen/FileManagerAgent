package com.example.filemanageragent.ui.feature.agent

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.example.filemanageragent.ui.FileMateAppIcon

@Composable
internal fun AgentMessageBubble(
    message: AgentChatEntry,
    onConfigureApiKey: () -> Unit,
) {
    val isUser = message.isUser
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = if (isUser) Arrangement.End else Arrangement.Start,
        verticalAlignment = Alignment.Top,
    ) {
        if (!isUser) {
            AgentAvatar()
        }

        Column(
            modifier = if (isUser) {
                Modifier.widthIn(max = 300.dp)
            } else {
                Modifier
                    .padding(start = 8.dp)
                    .weight(weight = 1f, fill = false)
                    .widthIn(max = 280.dp)
            },
            horizontalAlignment = if (isUser) Alignment.End else Alignment.Start,
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (message.attachments.isNotEmpty()) {
                AgentMessageAttachments(attachments = message.attachments)
            }
            if (message.content.isNotBlank() || message.action != null) {
                AgentMessageTextBubble(
                    message = message,
                    onConfigureApiKey = onConfigureApiKey,
                )
            }
        }
    }
}

@Composable
private fun AgentMessageTextBubble(
    message: AgentChatEntry,
    onConfigureApiKey: () -> Unit,
) {
    val isUser = message.isUser
    Surface(
        color = if (isUser) {
            MaterialTheme.colorScheme.primary
        } else {
            MaterialTheme.colorScheme.primaryContainer
        },
        contentColor = if (isUser) {
            MaterialTheme.colorScheme.onPrimary
        } else {
            MaterialTheme.colorScheme.onPrimaryContainer
        },
        shape = if (isUser) UserBubbleShape else AssistantBubbleShape,
        border = if (isUser) {
            null
        } else {
            BorderStroke(
                width = 1.dp,
                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.16f),
            )
        },
        tonalElevation = 0.dp,
    ) {
        Column(
            modifier = Modifier.padding(
                horizontal = 14.dp,
                vertical = 11.dp,
            ),
        ) {
            if (message.content.isNotBlank()) {
                if (isUser) {
                    Text(
                        text = message.content,
                        style = MaterialTheme.typography.bodyMedium,
                    )
                } else {
                    AgentMarkdownText(text = message.content)
                }
            }
            if (message.action == AgentChatAction.CONFIGURE_API_KEY) {
                TextButton(
                    onClick = onConfigureApiKey,
                    modifier = Modifier.padding(top = 4.dp),
                ) {
                    Text("去配置 API Key")
                }
            }
        }
    }
}

@Composable
internal fun AgentThinkingBubble() {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.Start,
        verticalAlignment = Alignment.Top,
    ) {
        AgentAvatar()
        Surface(
            modifier = Modifier
                .padding(start = 8.dp)
                .weight(weight = 1f, fill = false)
                .widthIn(max = 280.dp),
            color = MaterialTheme.colorScheme.primaryContainer,
            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
            shape = AssistantBubbleShape,
            border = BorderStroke(
                width = 1.dp,
                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.16f),
            ),
            tonalElevation = 0.dp,
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 11.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(9.dp),
            ) {
                CircularProgressIndicator(
                    modifier = Modifier.size(16.dp),
                    strokeWidth = 2.dp,
                    color = MaterialTheme.colorScheme.primary,
                )
                Text(
                    text = "正在理解你的请求…",
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
        }
    }
}

@Composable
private fun AgentAvatar() {
    FileMateAppIcon(
        modifier = Modifier.size(34.dp),
        cornerRadius = 10.dp,
                contentDescription = "FileMate Agent",
    )
}

private val AssistantBubbleShape = RoundedCornerShape(
    topStart = 6.dp,
    topEnd = 18.dp,
    bottomEnd = 18.dp,
    bottomStart = 18.dp,
)

private val UserBubbleShape = RoundedCornerShape(
    topStart = 18.dp,
    topEnd = 6.dp,
    bottomEnd = 18.dp,
    bottomStart = 18.dp,
)
