package com.example.filemanageragent.ui.feature.timeline

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.DriveFileMove
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.FolderZip
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.Restore
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.filemanageragent.domain.model.IndexedFile
import com.example.filemanageragent.ui.feature.files.FileTypeBadge
import com.example.filemanageragent.ui.feature.files.formatFileSize
import com.example.filemanageragent.ui.theme.FileManagerColors
import java.util.Locale

@Composable
internal fun TimelineList(
    events: List<TimelineEventUi>,
    totalEventCount: Int,
    summary: DailyActivitySummary,
    onOpenFile: (IndexedFile) -> Unit,
    onOpenDetails: (Long) -> Unit,
    onLocateFile: (Long) -> Unit,
    onOpenSummary: () -> Unit,
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 14.dp, bottom = 16.dp),
    ) {
        if (events.isEmpty()) {
            item {
                TimelineEmptyState(hasAnyActivity = totalEventCount > 0)
            }
        } else {
            itemsIndexed(events, key = { _, event -> event.id }) { index, event ->
                TimelineItem(
                    event = event,
                    isFirst = index == 0,
                    isLast = index == events.lastIndex,
                    onOpenFile = onOpenFile,
                    onOpenDetails = onOpenDetails,
                    onLocateFile = onLocateFile,
                )
            }
        }
        item {
            DailyActivitySummaryCard(
                summary = summary,
                onClick = onOpenSummary,
                modifier = Modifier.padding(start = 4.dp, end = 4.dp, top = 8.dp),
            )
        }
    }
}

@Composable
internal fun TimelineLoadingList() {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(start = 16.dp, end = 16.dp, top = 14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        repeat(4) {
            Row(modifier = Modifier.height(104.dp)) {
                Column(
                    modifier = Modifier
                        .width(62.dp)
                        .padding(top = 10.dp),
                    horizontalAlignment = Alignment.End,
                ) {
                    Box(Modifier.size(width = 34.dp, height = 10.dp).background(FileManagerColors.ResultDivider, RoundedCornerShape(5.dp)))
                    Spacer(Modifier.height(6.dp))
                    Box(Modifier.size(width = 26.dp, height = 8.dp).background(FileManagerColors.ResultDivider, RoundedCornerShape(4.dp)))
                }
                Spacer(Modifier.width(12.dp))
                Box(
                    Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .background(FileManagerColors.Surface, RoundedCornerShape(16.dp))
                        .border(1.dp, FileManagerColors.CardBorder, RoundedCornerShape(16.dp)),
                )
            }
        }
    }
}

@Composable
private fun TimelineEmptyState(hasAnyActivity: Boolean) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .height(220.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Box(
            modifier = Modifier
                .size(52.dp)
                .background(FileManagerColors.BlueSoft, RoundedCornerShape(16.dp)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.Outlined.History,
                contentDescription = null,
                tint = FileManagerColors.Blue,
                modifier = Modifier.size(25.dp),
            )
        }
        Text(
            text = if (hasAnyActivity) "没有符合筛选条件的活动" else "还没有文件活动",
            modifier = Modifier.padding(top = 12.dp),
            color = FileManagerColors.TextPrimary,
            fontSize = 14.sp,
            fontWeight = FontWeight.SemiBold,
        )
        Text(
            text = if (hasAnyActivity) "可以调整顶部标签或高级筛选条件" else "完成文件扫描或操作文件后，记录会显示在这里",
            modifier = Modifier.padding(top = 4.dp),
            color = FileManagerColors.TextMuted,
            fontSize = 11.sp,
        )
    }
}

@Composable
private fun TimelineItem(
    event: TimelineEventUi,
    isFirst: Boolean,
    isLast: Boolean,
    onOpenFile: (IndexedFile) -> Unit,
    onOpenDetails: (Long) -> Unit,
    onLocateFile: (Long) -> Unit,
) {
    val actionStyle = timelineActionStyle(event.action)

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(116.dp),
    ) {
        TimelineTimeColumn(event.time, event.day)
        TimelineNode(
            style = actionStyle,
            isFirst = isFirst,
            isLast = isLast,
        )
        Spacer(Modifier.width(6.dp))
        FileActivityCard(
            event = event,
            actionStyle = actionStyle,
            onOpenFile = onOpenFile,
            onOpenDetails = onOpenDetails,
            onLocateFile = onLocateFile,
            modifier = Modifier.weight(1f),
        )
    }
}

@Composable
private fun TimelineTimeColumn(time: String, day: String) {
    Column(
        modifier = Modifier
            .width(50.dp)
            .padding(top = 10.dp, end = 4.dp),
        horizontalAlignment = Alignment.End,
    ) {
        Text(
            text = time,
            modifier = Modifier.fillMaxWidth(),
            color = FileManagerColors.OverviewTitle,
            fontSize = 13.sp,
            lineHeight = 16.sp,
            fontWeight = FontWeight.Medium,
            textAlign = TextAlign.End,
        )
        Text(
            text = day,
            modifier = Modifier.fillMaxWidth(),
            color = FileManagerColors.TextMuted,
            fontSize = 10.sp,
            lineHeight = 12.sp,
            textAlign = TextAlign.End,
        )
    }
}

@Composable
private fun TimelineNode(
    style: TimelineActionStyle,
    isFirst: Boolean,
    isLast: Boolean,
) {
    val lineColor = FileManagerColors.TimelineLine
    Box(
        modifier = Modifier
            .width(24.dp)
            .fillMaxHeight()
            .drawBehind {
                val centerX = size.width / 2f
                val nodeCenterY = 28.dp.toPx()
                if (!isFirst) {
                    drawLine(
                        color = lineColor,
                        start = Offset(centerX, 0f),
                        end = Offset(centerX, nodeCenterY),
                        strokeWidth = 1.25.dp.toPx(),
                    )
                }
                if (!isLast) {
                    drawLine(
                        color = lineColor,
                        start = Offset(centerX, nodeCenterY),
                        end = Offset(centerX, size.height),
                        strokeWidth = 1.25.dp.toPx(),
                    )
                }
            },
        contentAlignment = Alignment.TopCenter,
    ) {
        Box(
            modifier = Modifier
                .padding(top = 18.dp)
                .size(20.dp)
                .background(style.container, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Box(
                modifier = Modifier
                    .size(15.dp)
                    .background(style.accent, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = style.icon,
                    contentDescription = null,
                    tint = FileManagerColors.OnAccent,
                    modifier = Modifier.size(9.dp),
                )
            }
        }
    }
}

@Composable
private fun FileActivityCard(
    event: TimelineEventUi,
    actionStyle: TimelineActionStyle,
    onOpenFile: (IndexedFile) -> Unit,
    onOpenDetails: (Long) -> Unit,
    onLocateFile: (Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    Card(
        modifier = modifier.height(104.dp),
        shape = RoundedCornerShape(17.dp),
        colors = CardDefaults.cardColors(containerColor = FileManagerColors.Surface),
        border = BorderStroke(1.dp, FileManagerColors.CardBorder),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(start = 12.dp, top = 10.dp, bottom = 10.dp, end = 3.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            FileTypeBadge(
                fileName = event.fileName,
                modifier = Modifier.size(44.dp),
                category = event.file?.category,
            )
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(start = 10.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    TimelineActionLabel(event.action, actionStyle)
                    Text(
                        text = event.fileName,
                        modifier = Modifier
                            .weight(1f)
                            .padding(start = 7.dp),
                        color = FileManagerColors.TextPrimary,
                        fontSize = 13.sp,
                        lineHeight = 16.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    TimelineEventMenu(
                        event = event,
                        onOpenFile = onOpenFile,
                        onOpenDetails = onOpenDetails,
                        onLocateFile = onLocateFile,
                    )
                }
                Text(
                    text = "${timelineFileSize(event)}  ·  ${timelineFileTypeName(event.fileName)}",
                    modifier = Modifier.padding(top = 2.dp),
                    color = FileManagerColors.TextSubtle,
                    fontSize = 11.sp,
                    lineHeight = 15.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = timelineActivityDescription(event),
                    modifier = Modifier.padding(top = 2.dp),
                    color = FileManagerColors.TextSubtle,
                    fontSize = 11.sp,
                    lineHeight = 14.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun TimelineActionLabel(action: String, style: TimelineActionStyle) {
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = style.container,
        shadowElevation = 0.dp,
    ) {
        Text(
            text = action,
            modifier = Modifier.padding(horizontal = 7.dp, vertical = 4.dp),
            color = style.accent,
            fontSize = 10.sp,
            lineHeight = 12.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
        )
    }
}

@Composable
private fun TimelineEventMenu(
    event: TimelineEventUi,
    onOpenFile: (IndexedFile) -> Unit,
    onOpenDetails: (Long) -> Unit,
    onLocateFile: (Long) -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        IconButton(
            onClick = { expanded = true },
            modifier = Modifier.size(36.dp),
        ) {
            Icon(
                imageVector = Icons.Outlined.MoreVert,
                contentDescription = "${event.fileName} 的更多操作",
                tint = FileManagerColors.ResultMenu,
                modifier = Modifier.size(20.dp),
            )
        }
        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
        ) {
            val file = event.file
            if (file == null) {
                DropdownMenuItem(
                    text = { Text("文件当前不可用") },
                    leadingIcon = { Icon(Icons.Outlined.Info, contentDescription = null) },
                    enabled = false,
                    onClick = {},
                )
            } else {
                DropdownMenuItem(
                    text = { Text("查看文件详情") },
                    leadingIcon = { Icon(Icons.Outlined.Info, contentDescription = null) },
                    onClick = {
                        expanded = false
                        onOpenDetails(file.id)
                    },
                )
                DropdownMenuItem(
                    text = { Text("打开文件") },
                    leadingIcon = { Icon(Icons.AutoMirrored.Outlined.OpenInNew, contentDescription = null) },
                    onClick = {
                        expanded = false
                        onOpenFile(file)
                    },
                )
                DropdownMenuItem(
                    text = { Text("定位文件") },
                    leadingIcon = { Icon(Icons.Outlined.FolderOpen, contentDescription = null) },
                    onClick = {
                        expanded = false
                        onLocateFile(file.id)
                    },
                )
            }
        }
    }
}

private data class TimelineActionStyle(
    val accent: Color,
    val container: Color,
    val icon: ImageVector,
)

@Composable
private fun timelineActionStyle(action: String): TimelineActionStyle = when (action) {
    "新增" -> TimelineActionStyle(FileManagerColors.Blue, FileManagerColors.BlueSoft, Icons.Outlined.Add)
    "修改", "重命名" -> TimelineActionStyle(FileManagerColors.Mint, FileManagerColors.MintSoft, Icons.Outlined.Edit)
    "打开" -> TimelineActionStyle(FileManagerColors.Blue, FileManagerColors.BlueSoft, Icons.AutoMirrored.Outlined.OpenInNew)
    "移动" -> TimelineActionStyle(FileManagerColors.Orange, FileManagerColors.AmberSoft, Icons.AutoMirrored.Outlined.DriveFileMove)
    "移入回收站", "永久删除" -> TimelineActionStyle(FileManagerColors.Purple, FileManagerColors.PurpleSoft, Icons.Outlined.DeleteOutline)
    "解压预览" -> TimelineActionStyle(FileManagerColors.Orange, FileManagerColors.OrangeSoft, Icons.Outlined.FolderZip)
    "收藏" -> TimelineActionStyle(FileManagerColors.Amber, FileManagerColors.AmberSoft, Icons.Rounded.Star)
    "取消收藏" -> TimelineActionStyle(FileManagerColors.Slate, FileManagerColors.RelevanceNeutralSoft, Icons.Outlined.StarBorder)
    "标记已处理" -> TimelineActionStyle(FileManagerColors.Mint, FileManagerColors.MintSoft, Icons.Outlined.CheckCircle)
    "恢复" -> TimelineActionStyle(FileManagerColors.Mint, FileManagerColors.MintSoft, Icons.Outlined.Restore)
    else -> TimelineActionStyle(FileManagerColors.Slate, FileManagerColors.RelevanceNeutralSoft, Icons.Outlined.History)
}

private fun timelineFileSize(event: TimelineEventUi): String = when {
    event.file != null -> formatFileSize(event.file.sizeBytes)
    event.detail.looksLikeFileSize() -> event.detail
    else -> "大小未知"
}

internal fun timelineFileTypeName(fileName: String): String = when (fileName.fileExtension()) {
    "pdf" -> "PDF 文档"
    "doc", "docx", "odt" -> "Word 文档"
    "xls", "xlsx", "csv", "ods" -> "Excel 表格"
    "ppt", "pptx", "odp" -> "PPT 演示"
    "txt", "md", "rtf" -> "文本文档"
    "jpg", "jpeg", "png", "gif", "webp", "heic", "bmp", "svg" -> "图片"
    "apk", "xapk", "apks" -> "Android 安装包"
    "zip", "rar", "7z", "tar", "gz" -> "压缩包"
    "mp4", "mkv", "mov", "avi", "webm", "3gp" -> "视频"
    "mp3", "wav", "flac", "aac", "m4a", "ogg" -> "音频"
    else -> fileName.fileExtension().uppercase(Locale.ROOT).ifBlank { "其他文件" }
}

internal fun timelineFileGroup(fileName: String): String = when (fileName.fileExtension()) {
    "pdf", "doc", "docx", "odt", "xls", "xlsx", "csv", "ods", "ppt", "pptx", "odp", "txt", "md", "rtf" -> "文档"
    "jpg", "jpeg", "png", "gif", "webp", "heic", "bmp", "svg" -> "图片"
    "apk", "xapk", "apks" -> "安装包"
    "zip", "rar", "7z", "tar", "gz" -> "压缩包"
    "mp4", "mkv", "mov", "avi", "webm", "3gp", "mp3", "wav", "flac", "aac", "m4a", "ogg" -> "音视频"
    else -> "其他"
}

@Composable
private fun timelineActivityDescription(event: TimelineEventUi) = buildAnnotatedString {
    val highlightStyle = SpanStyle(color = FileManagerColors.Blue, fontWeight = FontWeight.Medium)
    when (event.action) {
        "新增" -> {
            append("通过 ")
            withStyle(highlightStyle) { append(event.source) }
            append(" 记录新文件")
        }
        "打开" -> {
            append("在 ")
                    withStyle(highlightStyle) { append("FileMate") }
            append(" 中打开")
        }
        "修改" -> {
            append("由 ")
            withStyle(highlightStyle) { append(event.source) }
            append(" 修改")
        }
        "重命名" -> {
            append("由 ")
            withStyle(highlightStyle) { append(event.source) }
            append(" 重命名")
            if (event.detail.isNotBlank()) append(" · ${event.detail}")
        }
        "移入回收站" -> {
            append("由 ")
            withStyle(highlightStyle) { append(event.source) }
            append(" 移入回收站")
        }
        "标记已处理" -> {
            append("在 ")
            withStyle(highlightStyle) { append(event.detail.ifBlank { event.source }) }
            append(" 标记为已处理")
        }
        else -> {
            append("由 ")
            withStyle(highlightStyle) { append(event.source) }
            append(" 完成")
            if (event.detail.isNotBlank() && !event.detail.looksLikeFileSize() && event.detail != event.source) {
                append(" · ${event.detail}")
            }
        }
    }
}

private fun String.fileExtension(): String = substringAfterLast('.', "").lowercase(Locale.ROOT)

private fun String.looksLikeFileSize(): Boolean =
    matches(Regex("^\\d+(?:\\.\\d+)?\\s*(?:B|KB|MB|GB|TB)$", RegexOption.IGNORE_CASE))
