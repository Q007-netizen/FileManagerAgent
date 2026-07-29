package com.example.filemanageragent.ui.feature.inbox

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.DriveFileMove
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.filemanageragent.domain.model.IndexedFile
import com.example.filemanageragent.ui.feature.files.FileTypeBadge
import com.example.filemanageragent.ui.feature.files.formatFileSize
import com.example.filemanageragent.ui.feature.preview.FilePreviewKind
import com.example.filemanageragent.ui.feature.preview.filePreviewKind
import com.example.filemanageragent.ui.feature.preview.previewActionLabel
import com.example.filemanageragent.ui.theme.FileManagerColors
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

internal data class InboxDateGroup(
    val title: String,
    val files: List<IndexedFile>,
)

@Composable
internal fun InboxFileList(
    files: List<IndexedFile>,
    pendingFiles: List<IndexedFile>,
    showSuggestion: Boolean,
    isWorking: Boolean,
    emptyTitle: String,
    emptyMessage: String,
    onViewSuggestions: () -> Unit,
    onOpen: (IndexedFile) -> Unit,
    onMove: (IndexedFile) -> Unit,
    onToggleFavorite: (IndexedFile) -> Unit,
    onLater: (IndexedFile) -> Unit,
    onDetails: (IndexedFile) -> Unit,
    onShare: (IndexedFile) -> Unit,
    onMarkProcessed: (IndexedFile) -> Unit,
    onMoveToTrash: (IndexedFile) -> Unit,
) {
    val groups = remember(files) { groupInboxFiles(files) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 84.dp),
        verticalArrangement = Arrangement.spacedBy(0.dp),
    ) {
        if (showSuggestion && pendingFiles.isNotEmpty()) {
            item(key = "inbox-suggestion") {
                InboxSuggestionCard(
                    pendingFiles = pendingFiles,
                    onViewSuggestions = onViewSuggestions,
                    modifier = Modifier.padding(bottom = 8.dp),
                )
            }
        }
        if (groups.isEmpty()) {
            item(key = "inbox-empty") {
                InboxListEmptyState(emptyTitle, emptyMessage)
            }
        } else {
            groups.forEach { group ->
                item(key = "inbox-header-${group.title}") {
                    InboxDateHeader(group.title, group.files.size)
                }
                item(key = "inbox-group-${group.title}") {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp),
                        color = Color.White,
                        border = BorderStroke(1.dp, FileManagerColors.CardBorder),
                        shadowElevation = 0.dp,
                    ) {
                        Column {
                            group.files.forEachIndexed { index, file ->
                                InboxFileItem(
                                    file = file,
                                    enabled = !isWorking,
                                    onOpen = { onOpen(file) },
                                    onMove = { onMove(file) },
                                    onToggleFavorite = { onToggleFavorite(file) },
                                    onLater = { onLater(file) },
                                    onDetails = { onDetails(file) },
                                    onShare = { onShare(file) },
                                    onMarkProcessed = { onMarkProcessed(file) },
                                    onMoveToTrash = { onMoveToTrash(file) },
                                )
                                if (index != group.files.lastIndex) {
                                    HorizontalDivider(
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
    }
}

@Composable
internal fun InboxBatchOrganizeBar(
    fileCount: Int,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val shape = RoundedCornerShape(24.dp)
    Row(
        modifier = modifier
            .fillMaxWidth(.74f)
            .height(46.dp)
            .shadow(
                elevation = 4.dp,
                shape = shape,
                ambientColor = FileManagerColors.Purple.copy(alpha = .16f),
                spotColor = FileManagerColors.Blue.copy(alpha = .2f),
            )
            .background(
                brush = Brush.horizontalGradient(
                    colors = listOf(FileManagerColors.InboxBatchStart, FileManagerColors.Purple),
                ),
                shape = shape,
            )
            .semantics {
                role = Role.Button
                contentDescription = "一键整理 $fileCount 个待整理文件"
            }
            .clickable(enabled = enabled, onClick = onClick)
            .padding(start = 14.dp, end = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = Icons.Outlined.AutoAwesome,
            contentDescription = null,
            tint = Color.White,
            modifier = Modifier.size(19.dp),
        )
        Text(
            text = "一键整理（$fileCount 个待整理文件）",
            modifier = Modifier
                .weight(1f)
                .padding(horizontal = 8.dp),
            color = Color.White,
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Box(
            modifier = Modifier
                .size(30.dp)
                .background(Color.White.copy(alpha = .2f), CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Outlined.KeyboardArrowRight,
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.size(19.dp),
            )
        }
    }
}

@Composable
private fun InboxDateHeader(title: String, fileCount: Int) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(38.dp)
            .padding(top = 10.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = title,
            modifier = Modifier.weight(1f),
            color = FileManagerColors.TextPrimary,
            fontSize = 15.sp,
            fontWeight = FontWeight.SemiBold,
        )
        Text(
            text = "$fileCount 个文件",
            color = FileManagerColors.SearchPlaceholder,
            fontSize = 11.sp,
        )
    }
}

@Composable
private fun InboxFileItem(
    file: IndexedFile,
    enabled: Boolean,
    onOpen: () -> Unit,
    onMove: () -> Unit,
    onToggleFavorite: () -> Unit,
    onLater: () -> Unit,
    onDetails: () -> Unit,
    onShare: () -> Unit,
    onMarkProcessed: () -> Unit,
    onMoveToTrash: () -> Unit,
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(62.dp)
                .padding(start = 12.dp, end = 4.dp, top = 8.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            FileTypeBadge(
                fileName = file.displayName,
                modifier = Modifier.size(width = 40.dp, height = 44.dp),
                category = file.category,
            )
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(start = 10.dp),
            ) {
                Text(
                    text = file.displayName,
                    color = FileManagerColors.TextPrimary,
                    fontSize = 13.sp,
                    lineHeight = 17.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Row(
                    modifier = Modifier.padding(top = 3.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "${formatFileSize(file.sizeBytes)} · 来自${inboxFileSource(file)} · ${inboxFileTime(file)}",
                        modifier = Modifier.weight(1f),
                        color = FileManagerColors.TextMuted,
                        fontSize = 10.sp,
                        lineHeight = 14.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (file.isProcessed) {
                        ProcessedStatusBadge()
                    }
                }
            }
            InboxFileMoreMenu(
                file = file,
                enabled = enabled,
                onDetails = onDetails,
                onOpen = onOpen,
                onMove = onMove,
                onShare = onShare,
                onToggleFavorite = onToggleFavorite,
                onMarkProcessed = onMarkProcessed,
                onMoveToTrash = onMoveToTrash,
            )
        }
        HorizontalDivider(
            thickness = 1.dp,
            color = FileManagerColors.ResultDivider,
        )
        InboxFileActionBar(
            file = file,
            enabled = enabled,
            onOpen = onOpen,
            onMove = onMove,
            onToggleFavorite = onToggleFavorite,
            onLater = onLater,
        )
    }
}

@Composable
private fun InboxFileActionBar(
    file: IndexedFile,
    enabled: Boolean,
    onOpen: () -> Unit,
    onMove: () -> Unit,
    onToggleFavorite: () -> Unit,
    onLater: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(39.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        InboxQuickAction(
            previewActionLabel(file),
            if (filePreviewKind(file) == FilePreviewKind.EXTERNAL) Icons.AutoMirrored.Outlined.OpenInNew else Icons.Outlined.Visibility,
            FileManagerColors.Blue,
            enabled,
            onOpen,
        )
        InboxActionDivider()
        InboxQuickAction("移动", Icons.AutoMirrored.Outlined.DriveFileMove, FileManagerColors.OverviewTitle, enabled, onMove)
        InboxActionDivider()
        InboxQuickAction(
            label = if (file.isFavorite) "已收藏" else "收藏",
            icon = if (file.isFavorite) Icons.Rounded.Star else Icons.Outlined.StarBorder,
            accent = FileManagerColors.Amber,
            enabled = enabled,
            onClick = onToggleFavorite,
        )
        InboxActionDivider()
        InboxQuickAction(
            label = if (file.isProcessed) "已处理" else "稍后处理",
            icon = if (file.isProcessed) Icons.Outlined.CheckCircle else Icons.Outlined.Schedule,
            accent = if (file.isProcessed) FileManagerColors.Mint else FileManagerColors.Purple,
            enabled = enabled && !file.isProcessed,
            onClick = onLater,
        )
    }
}

@Composable
private fun RowScope.InboxQuickAction(
    label: String,
    icon: ImageVector,
    accent: Color,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .weight(1f)
            .height(39.dp)
            .clickable(enabled = enabled, onClick = onClick),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = if (enabled) accent else FileManagerColors.TextMuted,
            modifier = Modifier.size(17.dp),
        )
        Text(
            text = label,
            modifier = Modifier.padding(start = 4.dp),
            color = if (enabled) FileManagerColors.ResultAction else FileManagerColors.TextMuted,
            fontSize = 10.sp,
            maxLines = 1,
        )
    }
}

@Composable
private fun InboxActionDivider() {
    Box(
        modifier = Modifier
            .width(1.dp)
            .height(16.dp)
            .background(FileManagerColors.ResultDivider),
    )
}

@Composable
private fun ProcessedStatusBadge() {
    Surface(
        modifier = Modifier.padding(start = 6.dp),
        shape = RoundedCornerShape(10.dp),
        color = FileManagerColors.MintSoft,
        shadowElevation = 0.dp,
    ) {
        Text(
            text = "已处理",
            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
            color = FileManagerColors.Mint,
            fontSize = 9.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
        )
    }
}

@Composable
private fun InboxFileMoreMenu(
    file: IndexedFile,
    enabled: Boolean,
    onDetails: () -> Unit,
    onOpen: () -> Unit,
    onMove: () -> Unit,
    onShare: () -> Unit,
    onToggleFavorite: () -> Unit,
    onMarkProcessed: () -> Unit,
    onMoveToTrash: () -> Unit,
) {
    var expanded by remember(file.id) { mutableStateOf(false) }
    Box {
        IconButton(
            onClick = { expanded = true },
            enabled = enabled,
            modifier = Modifier.size(36.dp),
        ) {
            Icon(
                imageVector = Icons.Outlined.MoreVert,
                contentDescription = "${file.displayName} 的更多操作",
                tint = FileManagerColors.ResultMenu,
                modifier = Modifier.size(20.dp),
            )
        }
        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
        ) {
            InboxMenuItem("查看详情", Icons.Outlined.Info) { expanded = false; onDetails() }
            InboxMenuItem("打开文件", Icons.AutoMirrored.Outlined.OpenInNew) { expanded = false; onOpen() }
            InboxMenuItem("移动到", Icons.AutoMirrored.Outlined.DriveFileMove) { expanded = false; onMove() }
            InboxMenuItem("分享文件", Icons.Outlined.Share) { expanded = false; onShare() }
            InboxMenuItem(
                if (file.isFavorite) "取消收藏" else "添加收藏",
                if (file.isFavorite) Icons.Rounded.Star else Icons.Outlined.StarBorder,
            ) { expanded = false; onToggleFavorite() }
            if (!file.isProcessed) {
                InboxMenuItem("标记为已处理", Icons.Outlined.CheckCircle) { expanded = false; onMarkProcessed() }
            }
            InboxMenuItem(
                label = "移入回收站",
                icon = Icons.Outlined.DeleteOutline,
                destructive = true,
            ) { expanded = false; onMoveToTrash() }
        }
    }
}

@Composable
private fun InboxMenuItem(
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
private fun InboxListEmptyState(title: String, message: String) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .height(260.dp),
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
                imageVector = Icons.Outlined.FolderOpen,
                contentDescription = null,
                tint = FileManagerColors.Blue,
                modifier = Modifier.size(25.dp),
            )
        }
        Text(
            text = title,
            modifier = Modifier.padding(top = 12.dp),
            color = FileManagerColors.TextPrimary,
            fontSize = 14.sp,
            fontWeight = FontWeight.SemiBold,
        )
        Text(
            text = message,
            modifier = Modifier.padding(top = 4.dp),
            color = FileManagerColors.TextMuted,
            fontSize = 11.sp,
            maxLines = 2,
        )
    }
}

internal fun groupInboxFiles(files: List<IndexedFile>): List<InboxDateGroup> {
    val zoneId = ZoneId.systemDefault()
    val today = LocalDate.now(zoneId)
    val yesterday = today.minusDays(1)
    val groups = linkedMapOf(
        "今天" to mutableListOf<IndexedFile>(),
        "昨天" to mutableListOf<IndexedFile>(),
        "更早" to mutableListOf<IndexedFile>(),
    )
    files.sortedByDescending(::inboxTimestamp).forEach { file ->
        val fileDate = Instant.ofEpochMilli(inboxTimestamp(file)).atZone(zoneId).toLocalDate()
        val group = when (fileDate) {
            today -> "今天"
            yesterday -> "昨天"
            else -> "更早"
        }
        groups.getValue(group) += file
    }
    return groups.mapNotNull { (title, groupedFiles) ->
        groupedFiles.takeIf { it.isNotEmpty() }?.let { InboxDateGroup(title, it) }
    }
}

internal fun inboxTimestamp(file: IndexedFile): Long =
    file.discoveredAtMillis.takeIf { it > 0L } ?: file.modifiedAtMillis

private fun inboxFileTime(file: IndexedFile): String =
    DateTimeFormatter.ofPattern("HH:mm", Locale.CHINA)
        .format(Instant.ofEpochMilli(inboxTimestamp(file)).atZone(ZoneId.systemDefault()))

private fun inboxFileSource(file: IndexedFile): String {
    val location = "${file.parentUri.orEmpty()} ${file.rootTreeUri}".lowercase(Locale.ROOT)
    return when {
        "wxwork" in location || "wework" in location -> "企业微信"
        "micromsg" in location || "wechat" in location || "tencent" in location -> "微信"
        "browser" in location || "chrome" in location -> "浏览器"
        "mail" in location || "email" in location -> "邮件"
        "drive" in location || "cloud" in location -> "云盘"
        "download" in location -> "系统下载"
        else -> "本地"
    }
}
