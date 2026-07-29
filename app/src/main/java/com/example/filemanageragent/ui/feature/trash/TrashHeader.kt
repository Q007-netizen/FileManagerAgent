package com.example.filemanageragent.ui.feature.trash

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.NotificationsNone
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.filemanageragent.data.preferences.TrashRetentionPeriod
import com.example.filemanageragent.domain.model.TrashItem
import com.example.filemanageragent.ui.feature.files.formatFileSize
import com.example.filemanageragent.ui.theme.FileManagerColors

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun TrashTopBar(onOpenSettings: () -> Unit) {
    TopAppBar(
        modifier = Modifier.height(56.dp),
        title = {
            Text(
                text = "回收站",
                color = FileManagerColors.TextPrimary,
                fontSize = 20.sp,
                fontWeight = FontWeight.SemiBold,
            )
        },
        navigationIcon = {
            Box(
                modifier = Modifier.size(48.dp),
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    modifier = Modifier
                        .size(32.dp)
                        .background(FileManagerColors.PurpleSoft, RoundedCornerShape(10.dp)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Outlined.DeleteOutline,
                        contentDescription = null,
                        tint = FileManagerColors.Purple,
                        modifier = Modifier.size(19.dp),
                    )
                }
            }
        },
        actions = {
            Surface(
                onClick = onOpenSettings,
                modifier = Modifier.size(40.dp),
                shape = RoundedCornerShape(10.dp),
                color = Color.White,
                border = BorderStroke(1.dp, FileManagerColors.CardBorder.copy(alpha = .55f)),
                shadowElevation = 0.dp,
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Outlined.Settings,
                        contentDescription = "回收站设置",
                        tint = FileManagerColors.TextSecondary,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
            Spacer(Modifier.width(12.dp))
        },
        windowInsets = WindowInsets(0.dp),
        colors = TopAppBarDefaults.topAppBarColors(containerColor = FileManagerColors.Background),
    )
}

@Composable
internal fun TrashSummaryCard(
    items: List<TrashItem>,
    retentionPeriod: TrashRetentionPeriod,
    modifier: Modifier = Modifier,
) {
    val summary = trashSummary(items)
    val shape = RoundedCornerShape(14.dp)

    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(158.dp)
            .background(
                brush = Brush.horizontalGradient(
                    colors = listOf(Color.White, FileManagerColors.TrashSummaryEnd),
                ),
                shape = shape,
            )
            .border(1.dp, FileManagerColors.TrashSummaryBorder.copy(alpha = .65f), shape)
            .padding(horizontal = 17.dp, vertical = 17.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(72.dp)
                .background(FileManagerColors.PurpleSoft, RoundedCornerShape(16.dp)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.Outlined.DeleteOutline,
                contentDescription = null,
                tint = FileManagerColors.Purple,
                modifier = Modifier.size(38.dp),
            )
        }
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
                .padding(start = 15.dp),
        ) {
            if (summary.fileCount == 0) {
                Text(
                    text = "回收站为空",
                    color = FileManagerColors.TextPrimary,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    text = "当前没有待清理文件",
                    modifier = Modifier.padding(top = 7.dp),
                    color = FileManagerColors.TextMuted,
                    fontSize = 12.sp,
                )
            } else {
                Text(
                    text = buildAnnotatedString {
                        append("回收站中有 ")
                        withStyle(SpanStyle(color = FileManagerColors.Blue, fontWeight = FontWeight.SemiBold)) {
                            append(summary.fileCount.toString())
                        }
                        append(" 个文件，占用 ")
                        withStyle(SpanStyle(color = FileManagerColors.Purple, fontWeight = FontWeight.SemiBold)) {
                            append(formatFileSize(summary.totalSizeBytes))
                        }
                    },
                    color = FileManagerColors.TextPrimary,
                    fontSize = 14.sp,
                    lineHeight = 19.sp,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    text = buildAnnotatedString {
                        append(
                            if (summary.earliestRemainingDays == Int.MAX_VALUE) {
                                "当前文件均为 "
                            } else {
                                "最早将在 "
                            },
                        )
                        withStyle(SpanStyle(color = trashCountdownColor(summary.earliestRemainingDays), fontWeight = FontWeight.SemiBold)) {
                            append(trashCountdownText(summary.earliestRemainingDays))
                        }
                    },
                    modifier = Modifier.padding(top = 7.dp),
                    color = FileManagerColors.TextPrimary,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                )
            }
            Spacer(Modifier.weight(1f))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Outlined.Info,
                    contentDescription = null,
                    tint = FileManagerColors.TextMuted,
                    modifier = Modifier.size(15.dp),
                )
                Text(
                    text = retentionPeriod.summaryDescription(),
                    modifier = Modifier.padding(start = 5.dp),
                    color = FileManagerColors.TextSubtle,
                    fontSize = 10.sp,
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
internal fun TrashSettingsDialog(
    retentionPeriod: TrashRetentionPeriod,
    isWorking: Boolean,
    onDismiss: () -> Unit,
    onRetentionSelected: (TrashRetentionPeriod) -> Unit,
    onPurgeExpired: () -> Unit,
    onOpenTrash: (() -> Unit)? = null,
) {
    var showRetentionPicker by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("回收站设置") },
        text = {
            Column {
                if (onOpenTrash != null) {
                    TrashSettingRow(
                        icon = Icons.Outlined.DeleteOutline,
                        title = "查看回收站文件",
                        description = "恢复或永久删除已移入的文件",
                        onClick = onOpenTrash,
                    )
                    HorizontalDivider(color = FileManagerColors.ResultDivider)
                }
                TrashSettingRow(
                    icon = Icons.Outlined.Schedule,
                    title = "自动删除周期",
                    description = retentionPeriod.label,
                    onClick = { showRetentionPicker = true },
                )
                HorizontalDivider(color = FileManagerColors.ResultDivider)
                TrashSettingRow(
                    icon = Icons.Outlined.CheckCircle,
                    title = "永久删除前再次确认",
                    description = "已开启",
                )
                HorizontalDivider(color = FileManagerColors.ResultDivider)
                TrashSettingRow(
                    icon = Icons.Outlined.NotificationsNone,
                    title = "到期删除通知",
                    description = "由系统通知权限控制",
                )
                Text(
                    text = "修改后的周期只用于之后移入的文件，已有文件仍按原到期时间处理。",
                    modifier = Modifier.padding(top = 12.dp),
                    color = FileManagerColors.TextMuted,
                    fontSize = 11.sp,
                )
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("完成") }
        },
        dismissButton = {
            TextButton(
                onClick = onPurgeExpired,
                enabled = !isWorking,
            ) { Text("立即清理到期文件") }
        },
    )

    if (showRetentionPicker) {
        TrashRetentionDialog(
            selected = retentionPeriod,
            onSelect = {
                onRetentionSelected(it)
                showRetentionPicker = false
            },
            onDismiss = { showRetentionPicker = false },
        )
    }
}

@Composable
private fun TrashSettingRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    description: String,
    onClick: (() -> Unit)? = null,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(36.dp)
                .background(FileManagerColors.BlueSoft, RoundedCornerShape(10.dp)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(icon, contentDescription = null, tint = FileManagerColors.Blue, modifier = Modifier.size(18.dp))
        }
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(start = 11.dp),
        ) {
            Text(title, color = FileManagerColors.TextSecondary, fontSize = 13.sp, fontWeight = FontWeight.Medium)
            Text(description, color = FileManagerColors.TextMuted, fontSize = 10.sp)
        }
        if (onClick != null) {
            Icon(
                imageVector = Icons.Outlined.ChevronRight,
                contentDescription = "修改$title",
                tint = FileManagerColors.TextMuted,
                modifier = Modifier.size(18.dp),
            )
        }
    }
}

@Composable
private fun TrashRetentionDialog(
    selected: TrashRetentionPeriod,
    onSelect: (TrashRetentionPeriod) -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("选择自动删除周期") },
        text = {
            Column {
                TrashRetentionPeriod.entries.forEach { period ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onSelect(period) }
                            .padding(vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(
                            selected = period == selected,
                            onClick = { onSelect(period) },
                        )
                        Column(modifier = Modifier.padding(start = 6.dp)) {
                            Text(
                                text = period.label,
                                color = FileManagerColors.TextSecondary,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Medium,
                            )
                            Text(
                                text = period.description,
                                color = FileManagerColors.TextMuted,
                                fontSize = 10.sp,
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("取消") }
        },
    )
}

private fun TrashRetentionPeriod.summaryDescription(): String = if (isPermanent) {
    "新文件：永久保留"
} else {
    "新文件：$label 后自动删除"
}

internal data class TrashSummary(
    val fileCount: Int,
    val totalSizeBytes: Long,
    val earliestRemainingDays: Int,
)

internal fun trashSummary(items: List<TrashItem>): TrashSummary = TrashSummary(
    fileCount = items.size,
    totalSizeBytes = items.sumOf { it.sizeBytes },
    earliestRemainingDays = items.minOfOrNull { trashRemainingDays(it) } ?: 0,
)

internal fun trashRemainingDays(item: TrashItem, now: Long = System.currentTimeMillis()): Int {
    if (item.expiresAtMillis == Long.MAX_VALUE) return Int.MAX_VALUE
    val remaining = item.expiresAtMillis - now
    if (remaining <= 0L) return 0
    return (((remaining - 1L) / DAY_MILLIS) + 1L).coerceAtMost(Int.MAX_VALUE.toLong()).toInt()
}

internal fun trashCountdownText(days: Int): String = when {
    days == Int.MAX_VALUE -> "永久保留"
    days <= 0 -> "今天删除"
    days == 1 -> "1 天后删除"
    else -> "$days 天后删除"
}

internal fun trashCountdownColor(days: Int): Color = when {
    days == Int.MAX_VALUE -> FileManagerColors.Blue
    days <= 3 -> FileManagerColors.Red
    days <= 7 -> FileManagerColors.TrashCountdownSoon
    days <= 15 -> FileManagerColors.Amber
    else -> FileManagerColors.TrashCountdownLater
}

private const val DAY_MILLIS = 24L * 60L * 60L * 1_000L
