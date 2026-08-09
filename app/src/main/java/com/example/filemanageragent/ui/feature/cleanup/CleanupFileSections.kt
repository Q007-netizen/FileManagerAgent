package com.example.filemanageragent.ui.feature.cleanup

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.CleaningServices
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.MoreVert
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.filemanageragent.domain.model.DuplicateGroup
import com.example.filemanageragent.domain.model.IndexedFile
import com.example.filemanageragent.ui.feature.files.FileTypeBadge
import com.example.filemanageragent.ui.feature.files.formatFileSize
import com.example.filemanageragent.ui.feature.preview.FilePreviewKind
import com.example.filemanageragent.ui.feature.preview.filePreviewKind
import com.example.filemanageragent.ui.feature.preview.previewActionLabel
import com.example.filemanageragent.ui.theme.FileManagerColors
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
internal fun CleanupSectionHeader(
    title: String,
    summary: String,
    icon: ImageVector,
    accent: Color,
    container: Color,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(top = 4.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(32.dp)
                .background(container, RoundedCornerShape(9.dp)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size(18.dp))
        }
        Text(
            text = title,
            modifier = Modifier.padding(start = 9.dp),
            color = FileManagerColors.TextPrimary,
            fontSize = 17.sp,
            fontWeight = FontWeight.SemiBold,
        )
        Text(
            text = summary,
            modifier = Modifier
                .weight(1f)
                .padding(start = 8.dp),
            color = FileManagerColors.TextMuted,
            fontSize = 11.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
internal fun DuplicateGroupCard(
    group: DuplicateGroup,
    onOpen: (IndexedFile) -> Unit,
    onShare: (IndexedFile) -> Unit,
    onToggleFavorite: (Long) -> Unit,
    onDetails: (Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    CleanupFileListCard(
        files = group.files,
        header = {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(FileManagerColors.PurpleSoft.copy(alpha = .55f))
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    imageVector = Icons.Outlined.Description,
                    contentDescription = null,
                    tint = FileManagerColors.Purple,
                    modifier = Modifier.size(18.dp),
                )
                Text(
                    text = "${group.files.size} 个完全相同",
                    modifier = Modifier.padding(start = 7.dp),
                    color = FileManagerColors.TextSecondary,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    text = "可释放 ${formatFileSize(group.reclaimableBytes)}",
                    modifier = Modifier
                        .weight(1f)
                        .padding(start = 8.dp),
                    color = FileManagerColors.Purple,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        },
        onOpen = onOpen,
        onShare = onShare,
        onToggleFavorite = onToggleFavorite,
        onDetails = onDetails,
        modifier = modifier,
    )
}

@Composable
internal fun LargeFileListCard(
    files: List<IndexedFile>,
    onOpen: (IndexedFile) -> Unit,
    onShare: (IndexedFile) -> Unit,
    onToggleFavorite: (Long) -> Unit,
    onDetails: (Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    CleanupFileListCard(
        files = files,
        onOpen = onOpen,
        onShare = onShare,
        onToggleFavorite = onToggleFavorite,
        onDetails = onDetails,
        modifier = modifier,
    )
}

@Composable
private fun CleanupFileListCard(
    files: List<IndexedFile>,
    onOpen: (IndexedFile) -> Unit,
    onShare: (IndexedFile) -> Unit,
    onToggleFavorite: (Long) -> Unit,
    onDetails: (Long) -> Unit,
    modifier: Modifier = Modifier,
    header: (@Composable () -> Unit)? = null,
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(10.dp),
        color = FileManagerColors.Surface,
        border = BorderStroke(1.dp, FileManagerColors.CardBorder.copy(alpha = .55f)),
        shadowElevation = 0.dp,
    ) {
        Column {
            header?.invoke()
            if (header != null && files.isNotEmpty()) {
                HorizontalDivider(color = FileManagerColors.ResultDivider)
            }
            files.forEachIndexed { index, file ->
                CleanupFileRow(
                    file = file,
                    onOpen = { onOpen(file) },
                    onShare = { onShare(file) },
                    onToggleFavorite = { onToggleFavorite(file.id) },
                    onDetails = { onDetails(file.id) },
                )
                if (index != files.lastIndex) {
                    HorizontalDivider(
                        modifier = Modifier.padding(start = 66.dp),
                        color = FileManagerColors.ResultDivider,
                    )
                }
            }
        }
    }
}

@Composable
private fun CleanupFileRow(
    file: IndexedFile,
    onOpen: () -> Unit,
    onShare: () -> Unit,
    onToggleFavorite: () -> Unit,
    onDetails: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(72.dp)
            .clickable(onClickLabel = "查看 ${file.displayName} 详情", onClick = onDetails)
            .padding(start = 10.dp, end = 4.dp, top = 9.dp, bottom = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        FileTypeBadge(
            fileName = file.displayName,
            category = file.category,
            modifier = Modifier.size(42.dp),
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
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = "${formatFileSize(file.sizeBytes)} · ${cleanupDateFormat.format(Date(file.modifiedAtMillis))}",
                modifier = Modifier.padding(top = 4.dp),
                color = FileManagerColors.TextMuted,
                fontSize = 10.sp,
                maxLines = 1,
            )
        }
        CleanupFileMenu(
            file = file,
            onOpen = onOpen,
            onShare = onShare,
            onToggleFavorite = onToggleFavorite,
            onDetails = onDetails,
        )
    }
}

@Composable
private fun CleanupFileMenu(
    file: IndexedFile,
    onOpen: () -> Unit,
    onShare: () -> Unit,
    onToggleFavorite: () -> Unit,
    onDetails: () -> Unit,
) {
    var expanded by remember(file.id) { mutableStateOf(false) }
    Box {
        IconButton(
            onClick = { expanded = true },
            modifier = Modifier.size(38.dp),
        ) {
            Icon(
                imageVector = Icons.Outlined.MoreVert,
                contentDescription = "${file.displayName} 的更多操作",
                tint = FileManagerColors.ResultMenu,
                modifier = Modifier.size(20.dp),
            )
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            CleanupMenuItem(
                previewActionLabel(file),
                if (filePreviewKind(file) == FilePreviewKind.EXTERNAL) Icons.AutoMirrored.Outlined.OpenInNew else Icons.Outlined.Visibility,
            ) { expanded = false; onOpen() }
            CleanupMenuItem("分享", Icons.Outlined.Share) { expanded = false; onShare() }
            CleanupMenuItem(
                if (file.isFavorite) "取消收藏" else "收藏",
                if (file.isFavorite) Icons.Rounded.Star else Icons.Outlined.StarBorder,
            ) { expanded = false; onToggleFavorite() }
            CleanupMenuItem("查看详情", Icons.Outlined.Info) { expanded = false; onDetails() }
        }
    }
}

@Composable
private fun CleanupMenuItem(
    label: String,
    icon: ImageVector,
    onClick: () -> Unit,
) {
    DropdownMenuItem(
        text = { Text(label, color = FileManagerColors.TextSecondary) },
        leadingIcon = { Icon(icon, contentDescription = null, tint = FileManagerColors.ResultAction) },
        onClick = onClick,
    )
}

@Composable
internal fun CleanupStatusPanel(
    detected: Boolean,
    isLoading: Boolean,
    title: String,
    message: String,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(10.dp),
        color = FileManagerColors.Surface,
        border = BorderStroke(1.dp, FileManagerColors.CardBorder.copy(alpha = .5f)),
        shadowElevation = 0.dp,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 15.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .background(
                        if (detected) FileManagerColors.ProfileGreenSoft else FileManagerColors.BlueSoft,
                        RoundedCornerShape(10.dp),
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = when {
                        isLoading -> Icons.Outlined.CleaningServices
                        detected -> Icons.Outlined.CheckCircle
                        else -> Icons.Outlined.Description
                    },
                    contentDescription = null,
                    tint = if (detected) FileManagerColors.ProfileGreen else FileManagerColors.Blue,
                    modifier = Modifier.size(20.dp),
                )
            }
            Column(modifier = Modifier.padding(start = 11.dp)) {
                Text(
                    text = title,
                    color = FileManagerColors.TextSecondary,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                )
                Text(
                    text = message,
                    modifier = Modifier.padding(top = 3.dp),
                    color = FileManagerColors.TextMuted,
                    fontSize = 11.sp,
                    lineHeight = 15.sp,
                )
            }
        }
    }
}

private val cleanupDateFormat = SimpleDateFormat("yyyy/MM/dd", Locale.CHINA)
