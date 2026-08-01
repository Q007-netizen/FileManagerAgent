package com.example.filemanageragent.ui.feature.agent

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.filemanageragent.data.remote.AttachmentDto
import com.example.filemanageragent.data.remote.AttachmentParseStatus
import com.example.filemanageragent.ui.feature.files.FileTypeBadge
import com.example.filemanageragent.ui.feature.files.formatFileSize

@Composable
internal fun AgentMessageAttachments(
    attachments: List<AttachmentDto>,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        attachments.forEach { attachment ->
            AgentMessageAttachmentItem(attachment)
        }
    }
}

@Composable
private fun AgentMessageAttachmentItem(attachment: AttachmentDto) {
    Surface(
        modifier = Modifier.widthIn(max = 260.dp),
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surface,
        contentColor = MaterialTheme.colorScheme.onSurface,
        border = BorderStroke(
            width = 1.dp,
            color = MaterialTheme.colorScheme.outlineVariant,
        ),
        tonalElevation = 0.dp,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            FileTypeBadge(fileName = attachment.fileName)
            Spacer(Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = attachment.fileName,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = "${formatFileSize(attachment.sizeBytes)} · ${attachmentStatusLabel(attachment.parseStatus)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

private fun attachmentStatusLabel(status: AttachmentParseStatus): String = when (status) {
    AttachmentParseStatus.QUEUED -> "等待处理"
    AttachmentParseStatus.PARSING -> "正在解析"
    AttachmentParseStatus.READY -> "已发送"
    AttachmentParseStatus.TRUNCATED -> "已发送 · 内容较长"
    AttachmentParseStatus.UNSUPPORTED -> "已发送 · 不支持解析"
    AttachmentParseStatus.FAILED -> "解析失败"
    AttachmentParseStatus.DELETED -> "附件已删除"
}
