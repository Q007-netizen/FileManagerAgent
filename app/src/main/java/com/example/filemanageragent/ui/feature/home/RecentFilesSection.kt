package com.example.filemanageragent.ui.feature.home

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.filemanageragent.domain.model.IndexedFile
import com.example.filemanageragent.ui.feature.files.FileTypeBadge
import com.example.filemanageragent.ui.feature.files.formatFileSize
import com.example.filemanageragent.ui.theme.FileManagerColors
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
internal fun RecentFilesSection(
    files: List<IndexedFile>,
    isLoading: Boolean,
    onOpenMore: () -> Unit,
    onOpenFile: (Long) -> Unit,
    onToggleFavorite: (Long) -> Unit,
) {
    Column(modifier = Modifier.padding(horizontal = HomeDimens.ScreenPadding)) {
        HomeSectionHeader(title = "最近文件", onAction = onOpenMore)
        Spacer(Modifier.height(HomeDimens.SectionHeaderGap))
        val shape = RoundedCornerShape(HomeDimens.StandardCardRadius)
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .border(HomeDimens.BorderWidth, FileManagerColors.CardBorder, shape),
            color = MaterialTheme.colorScheme.surface,
            shape = shape,
        ) {
            when {
                isLoading -> RecentFilesLoading()
                files.isEmpty() -> RecentFilesEmpty(onOpenMore)
                else -> Column {
                    files.take(3).forEachIndexed { index, file ->
                        RecentFileRow(
                            file = file,
                            onOpen = { onOpenFile(file.id) },
                            onToggleFavorite = { onToggleFavorite(file.id) },
                        )
                        if (index < files.take(3).lastIndex) {
                            HorizontalDivider(
                                modifier = Modifier.padding(start = 64.dp),
                                color = FileManagerColors.Divider,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun RecentFileRow(
    file: IndexedFile,
    onOpen: () -> Unit,
    onToggleFavorite: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 68.dp)
            .clickable(onClick = onOpen)
            .padding(start = 12.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        FileTypeBadge(
            fileName = file.displayName,
            modifier = Modifier.size(40.dp),
            category = file.category,
        )
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = file.displayName,
                color = FileManagerColors.TextSecondary,
                fontSize = 14.sp,
                lineHeight = 19.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = "${formatFileSize(file.sizeBytes)} · ${recentFileDateFormat.format(Date(file.modifiedAtMillis))}",
                color = FileManagerColors.TextMuted,
                fontSize = 11.sp,
                lineHeight = 15.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        IconButton(onClick = onToggleFavorite, modifier = Modifier.size(32.dp)) {
            Icon(
                imageVector = if (file.isFavorite) Icons.Rounded.Star else Icons.Outlined.StarBorder,
                contentDescription = if (file.isFavorite) "取消收藏 ${file.displayName}" else "收藏 ${file.displayName}",
                tint = if (file.isFavorite) FileManagerColors.Amber else FileManagerColors.TextMuted,
                modifier = Modifier.size(18.dp),
            )
        }
        IconButton(onClick = onOpen, modifier = Modifier.size(32.dp)) {
            Icon(
                imageVector = Icons.Outlined.MoreVert,
                contentDescription = "查看 ${file.displayName} 详情",
                tint = FileManagerColors.TextMuted,
                modifier = Modifier.size(19.dp),
            )
        }
    }
}

@Composable
private fun RecentFilesLoading() {
    Column(
        modifier = Modifier.fillMaxWidth().padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        repeat(3) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(10.dp)),
                )
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(.7f)
                            .height(12.dp)
                            .background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(6.dp)),
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(.45f)
                            .height(9.dp)
                            .background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(5.dp)),
                    )
                }
            }
        }
    }
}

@Composable
private fun RecentFilesEmpty(onOpenMore: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onOpenMore)
            .padding(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .background(FileManagerColors.BlueSoft, RoundedCornerShape(10.dp)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.Outlined.FolderOpen,
                contentDescription = null,
                tint = FileManagerColors.Blue,
                modifier = Modifier.size(21.dp),
            )
        }
        Column(modifier = Modifier.padding(start = 12.dp)) {
            Text(
                text = "还没有最近文件",
                color = FileManagerColors.TextSecondary,
                fontSize = 14.sp,
                fontWeight = FontWeight.Medium,
            )
            Text(
                text = "完成文件授权后，最近文件会显示在这里",
                color = FileManagerColors.TextMuted,
                fontSize = 12.sp,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

private val recentFileDateFormat = SimpleDateFormat("MM-dd HH:mm", Locale.CHINA)
