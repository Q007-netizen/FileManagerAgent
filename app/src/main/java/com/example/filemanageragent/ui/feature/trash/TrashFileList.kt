package com.example.filemanageragent.ui.feature.trash

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DeleteForever
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.Restore
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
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
import com.example.filemanageragent.data.preferences.TrashRetentionPeriod
import com.example.filemanageragent.domain.model.TrashItem
import com.example.filemanageragent.ui.feature.files.FileTypeBadge
import com.example.filemanageragent.ui.feature.files.formatFileSize
import com.example.filemanageragent.ui.theme.FileManagerColors
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

@Composable
internal fun TrashSelectionHeader(
    itemCount: Int,
    selectedCount: Int,
    onToggleAll: () -> Unit,
    onClearTrash: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(46.dp)
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Checkbox(
            checked = itemCount > 0 && selectedCount == itemCount,
            onCheckedChange = { onToggleAll() },
            modifier = Modifier.size(22.dp),
            colors = CheckboxDefaults.colors(
                checkedColor = FileManagerColors.Blue,
                uncheckedColor = Color(0xFFAAB3C2),
            ),
        )
        Text(
            text = buildAnnotatedString {
                append("已选 ")
                withStyle(SpanStyle(color = FileManagerColors.Blue, fontWeight = FontWeight.SemiBold)) {
                    append(selectedCount.toString())
                }
                append(" 项")
            },
            modifier = Modifier
                .weight(1f)
                .padding(start = 8.dp),
            color = FileManagerColors.OverviewTitle,
            fontSize = 13.sp,
        )
        TextButton(onClick = onClearTrash) {
            Text(
                text = "清空回收站",
                color = FileManagerColors.Blue,
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
            )
        }
    }
}

@Composable
internal fun TrashFileList(
    items: List<TrashItem>,
    selectedIds: Set<Long>,
    enabled: Boolean,
    onToggleSelection: (Long) -> Unit,
    onShowDetails: (TrashItem) -> Unit,
    onRestore: (TrashItem) -> Unit,
    onDelete: (TrashItem) -> Unit,
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 82.dp),
    ) {
        item(key = "trash-list-container") {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(10.dp),
                color = Color.White,
                border = BorderStroke(1.dp, FileManagerColors.CardBorder.copy(alpha = .55f)),
                shadowElevation = 0.dp,
            ) {
                Column {
                    items.forEachIndexed { index, item ->
                        TrashFileItem(
                            item = item,
                            selected = item.id in selectedIds,
                            enabled = enabled,
                            onToggleSelection = { onToggleSelection(item.id) },
                            onShowDetails = { onShowDetails(item) },
                            onRestore = { onRestore(item) },
                            onDelete = { onDelete(item) },
                        )
                        if (index != items.lastIndex) {
                            HorizontalDivider(
                                modifier = Modifier.padding(start = 84.dp),
                                thickness = 1.dp,
                                color = FileManagerColors.ResultDivider,
                            )
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun TrashFileItem(
    item: TrashItem,
    selected: Boolean,
    enabled: Boolean,
    onToggleSelection: () -> Unit,
    onShowDetails: () -> Unit,
    onRestore: () -> Unit,
    onDelete: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(76.dp)
            .background(if (selected) FileManagerColors.ResultBlueSoft.copy(alpha = .45f) else Color.White)
            .combinedClickable(
                enabled = enabled,
                onClick = onShowDetails,
                onLongClick = onToggleSelection,
            )
            .padding(start = 8.dp, end = 3.dp, top = 9.dp, bottom = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Checkbox(
            checked = selected,
            onCheckedChange = { onToggleSelection() },
            enabled = enabled,
            modifier = Modifier.size(22.dp),
            colors = CheckboxDefaults.colors(
                checkedColor = FileManagerColors.Blue,
                uncheckedColor = Color(0xFFAAB3C2),
            ),
        )
        Spacer(Modifier.width(8.dp))
        FileTypeBadge(
            fileName = item.originalName,
            modifier = Modifier.size(width = 40.dp, height = 42.dp),
            category = trashBadgeCategory(item.originalName),
        )
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(start = 9.dp),
        ) {
            Text(
                text = item.originalName,
                color = FileManagerColors.TextPrimary,
                fontSize = 13.sp,
                lineHeight = 17.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = "${formatFileSize(item.sizeBytes)} · ${trashDateTime(item.trashedAtMillis)} · ${trashFileTypeName(item.originalName)}",
                modifier = Modifier.padding(top = 4.dp),
                color = FileManagerColors.TextMuted,
                fontSize = 10.sp,
                lineHeight = 13.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        TrashCountdownLabel(trashRemainingDays(item))
        TrashFileMoreMenu(
            item = item,
            enabled = enabled,
            onShowDetails = onShowDetails,
            onRestore = onRestore,
            onDelete = onDelete,
        )
    }
}

@Composable
private fun TrashCountdownLabel(days: Int) {
    Text(
        text = trashCountdownText(days),
        modifier = Modifier.width(58.dp),
        color = trashCountdownColor(days),
        fontSize = 10.sp,
        lineHeight = 13.sp,
        fontWeight = FontWeight.Medium,
        maxLines = 2,
        textAlign = TextAlign.End,
    )
}

@Composable
private fun TrashFileMoreMenu(
    item: TrashItem,
    enabled: Boolean,
    onShowDetails: () -> Unit,
    onRestore: () -> Unit,
    onDelete: () -> Unit,
) {
    var expanded by remember(item.id) { mutableStateOf(false) }
    Box {
        IconButton(
            onClick = { expanded = true },
            enabled = enabled,
            modifier = Modifier.size(width = 32.dp, height = 36.dp),
        ) {
            Icon(
                imageVector = Icons.Outlined.MoreVert,
                contentDescription = "${item.originalName} 的更多操作",
                tint = FileManagerColors.ResultMenu,
                modifier = Modifier.size(19.dp),
            )
        }
        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
        ) {
            TrashMenuItem("查看详情", Icons.Outlined.Info) { expanded = false; onShowDetails() }
            TrashMenuItem("恢复文件", Icons.Outlined.Restore) { expanded = false; onRestore() }
            DropdownMenuItem(
                text = { Text("恢复到其他位置（后续版本）") },
                leadingIcon = { Icon(Icons.Outlined.FolderOpen, contentDescription = null) },
                enabled = false,
                onClick = {},
            )
            TrashMenuItem("永久删除", Icons.Outlined.DeleteForever, destructive = true) {
                expanded = false
                onDelete()
            }
            DropdownMenuItem(
                text = { Text("延长保留时间（后续版本）") },
                leadingIcon = { Icon(Icons.Outlined.Schedule, contentDescription = null) },
                enabled = false,
                onClick = {},
            )
        }
    }
}

@Composable
private fun TrashMenuItem(
    label: String,
    icon: ImageVector,
    destructive: Boolean = false,
    onClick: () -> Unit,
) {
    val color = if (destructive) FileManagerColors.Red else FileManagerColors.TextSecondary
    DropdownMenuItem(
        text = { Text(label, color = color) },
        leadingIcon = { Icon(icon, contentDescription = null, tint = color) },
        onClick = onClick,
    )
}

@Composable
internal fun TrashBatchActionBar(
    selectedCount: Int,
    enabled: Boolean,
    onRestore: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(Color.White),
    ) {
        HorizontalDivider(thickness = 1.dp, color = FileManagerColors.NavigationDivider)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(68.dp)
                .padding(horizontal = 16.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            TrashBatchButton(
                label = if (selectedCount > 0) "恢复（$selectedCount）" else "恢复",
                icon = Icons.Outlined.Restore,
                foreground = FileManagerColors.Blue,
                background = FileManagerColors.BlueSoft,
                border = FileManagerColors.TrashRestoreBorder,
                active = selectedCount > 0,
                enabled = enabled,
                onClick = onRestore,
                modifier = Modifier.weight(1f),
            )
            TrashBatchButton(
                label = if (selectedCount > 0) "永久删除（$selectedCount）" else "永久删除",
                icon = Icons.Outlined.DeleteForever,
                foreground = FileManagerColors.Red,
                background = FileManagerColors.TrashDeleteSoft,
                border = FileManagerColors.TrashDeleteBorder,
                active = selectedCount > 0,
                enabled = enabled,
                onClick = onDelete,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun TrashBatchButton(
    label: String,
    icon: ImageVector,
    foreground: Color,
    background: Color,
    border: Color,
    active: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier.height(48.dp),
        shape = RoundedCornerShape(10.dp),
        color = background.copy(alpha = if (active) 1f else .55f),
        border = BorderStroke(1.dp, border.copy(alpha = if (active) .65f else .35f)),
        shadowElevation = 0.dp,
    ) {
        Row(
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = foreground.copy(alpha = if (active) 1f else .45f),
                modifier = Modifier.size(19.dp),
            )
            Text(
                text = label,
                modifier = Modifier.padding(start = 7.dp),
                color = foreground.copy(alpha = if (active) 1f else .45f),
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
            )
        }
    }
}

@Composable
internal fun TrashEmptyState(
    retentionPeriod: TrashRetentionPeriod,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier.fillMaxSize(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Box(
            modifier = Modifier
                .size(132.dp)
                .background(FileManagerColors.PurpleSoft.copy(alpha = .7f), RoundedCornerShape(42.dp)),
            contentAlignment = Alignment.Center,
        ) {
            Box(
                modifier = Modifier
                    .size(84.dp)
                    .background(Color.White.copy(alpha = .88f), RoundedCornerShape(26.dp)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Outlined.DeleteOutline,
                    contentDescription = null,
                    tint = FileManagerColors.Purple,
                    modifier = Modifier.size(45.dp),
                )
            }
        }
        Text(
            text = "回收站为空",
            modifier = Modifier.padding(top = 18.dp),
            color = FileManagerColors.TextSecondary,
            fontSize = 16.sp,
            fontWeight = FontWeight.SemiBold,
        )
        Text(
            text = if (retentionPeriod.isPermanent) {
                "移入回收站的文件会永久保留，直到手动清理"
            } else {
                "之后移入的文件会在这里保留 ${retentionPeriod.label}"
            },
            modifier = Modifier.padding(top = 6.dp),
            color = FileManagerColors.TextMuted,
            fontSize = 12.sp,
        )
    }
}

@Composable
internal fun TrashItemDetailDialog(
    item: TrashItem,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("回收站文件详情") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                TrashDetailLine("文件名称", item.originalName)
                TrashDetailLine("文件大小", formatFileSize(item.sizeBytes))
                TrashDetailLine("文件类型", trashFileTypeName(item.originalName))
                TrashDetailLine("移入时间", trashDateTime(item.trashedAtMillis))
                TrashDetailLine("自动删除", trashCountdownText(trashRemainingDays(item)))
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("完成") }
        },
    )
}

@Composable
private fun TrashDetailLine(label: String, value: String) {
    Row(modifier = Modifier.fillMaxWidth()) {
        Text(label, modifier = Modifier.width(72.dp), color = FileManagerColors.TextMuted, fontSize = 12.sp)
        Text(value, modifier = Modifier.weight(1f), color = FileManagerColors.TextSecondary, fontSize = 12.sp)
    }
}

internal fun trashFileTypeName(fileName: String): String = when (fileName.trashExtension()) {
    "apk", "xapk", "apks" -> "安装包"
    "exe", "msi" -> "应用程序"
    "zip", "rar", "7z", "tar", "gz" -> "压缩包"
    "pdf" -> "PDF 文档"
    "xls", "xlsx", "csv", "ods" -> "Excel 表格"
    "doc", "docx", "odt" -> "Word 文档"
    "jpg", "jpeg", "png", "gif", "webp", "heic", "bmp", "svg" -> "图片"
    "txt", "md", "rtf" -> "文本文档"
    else -> fileName.trashExtension().uppercase(Locale.ROOT).ifBlank { "其他文件" }
}

private fun trashBadgeCategory(fileName: String): String = when (fileName.trashExtension()) {
    "apk", "xapk", "apks", "exe", "msi" -> "安装包"
    "zip", "rar", "7z", "tar", "gz" -> "压缩包"
    "pdf" -> "PDF"
    "xls", "xlsx", "csv", "ods" -> "Excel 表格"
    "doc", "docx", "odt" -> "Word 文档"
    "jpg", "jpeg", "png", "gif", "webp", "heic", "bmp", "svg" -> "图片"
    "txt", "md", "rtf" -> "文本文档"
    else -> "其他"
}

private fun trashDateTime(timestamp: Long): String =
    DateTimeFormatter.ofPattern("yyyy/MM/dd HH:mm", Locale.CHINA)
        .format(Instant.ofEpochMilli(timestamp).atZone(ZoneId.systemDefault()))

private fun String.trashExtension(): String = substringAfterLast('.', "").lowercase(Locale.ROOT)
