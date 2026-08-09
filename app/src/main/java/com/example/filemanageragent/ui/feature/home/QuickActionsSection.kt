package com.example.filemanageragent.ui.feature.home

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.StarOutline
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.filemanageragent.ui.theme.FileManagerColors

@Composable
internal fun QuickActionsSection(
    onOpenRecent: () -> Unit,
    onOpenInbox: () -> Unit,
    onOpenFavorites: () -> Unit,
    onOpenTrash: () -> Unit,
) {
    val actions = listOf(
        QuickAction("最近文件", Icons.Outlined.Schedule, FileManagerColors.Blue, FileManagerColors.SurfaceVariant, onOpenRecent),
        QuickAction("下载收件箱", Icons.Outlined.Download, FileManagerColors.Mint, FileManagerColors.SurfaceVariant, onOpenInbox),
        QuickAction("收藏", Icons.Outlined.StarOutline, FileManagerColors.Amber, FileManagerColors.SurfaceVariant, onOpenFavorites),
        QuickAction("回收站", Icons.Outlined.DeleteOutline, FileManagerColors.TextBody, FileManagerColors.SurfaceVariant, onOpenTrash),
    )
    Column(modifier = Modifier.padding(horizontal = HomeDimens.ScreenPadding)) {
        Text(
            text = "快捷操作",
            color = FileManagerColors.TextPrimary,
            fontSize = HomeDimens.SectionTitleSize,
            lineHeight = HomeDimens.SectionTitleLineHeight,
            fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold,
        )
        Spacer(Modifier.height(HomeDimens.SectionHeaderGap))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceEvenly,
        ) {
            actions.forEach { action ->
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .clickable(onClick = action.onClick)
                        .padding(vertical = 2.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .background(action.container, RoundedCornerShape(10.dp)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = action.icon,
                            contentDescription = null,
                            tint = action.accent,
                            modifier = Modifier.size(22.dp),
                        )
                    }
                    Text(
                        text = action.label,
                        color = FileManagerColors.TextSecondary,
                        fontSize = 12.sp,
                        lineHeight = 17.sp,
                        modifier = Modifier.padding(top = 8.dp),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

private data class QuickAction(
    val label: String,
    val icon: ImageVector,
    val accent: Color,
    val container: Color,
    val onClick: () -> Unit,
)
