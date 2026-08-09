package com.example.filemanageragent.ui.feature.profile

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.filemanageragent.ui.FileMateAppIcon
import com.example.filemanageragent.ui.feature.files.formatFileSize
import com.example.filemanageragent.ui.theme.FileManagerColors
import java.text.NumberFormat
import java.util.Locale

internal data class StorageSnapshot(
    val usedBytes: Long,
    val totalBytes: Long,
) {
    val usedFraction: Float
        get() = if (totalBytes <= 0L) 0f else (usedBytes.toDouble() / totalBytes.toDouble()).toFloat().coerceIn(0f, 1f)
}

@Composable
internal fun MyTopHeader(
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(top = 12.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = "我的",
                color = FileManagerColors.TextPrimary,
                fontSize = 30.sp,
                lineHeight = 36.sp,
                fontWeight = FontWeight.Bold,
            )
            Text(
                text = "个人中心与应用设置",
                modifier = Modifier.padding(top = 2.dp),
                color = FileManagerColors.TextSubtle,
                fontSize = 13.sp,
            )
        }
        Surface(
            modifier = Modifier.size(40.dp),
            shape = RoundedCornerShape(10.dp),
            color = FileManagerColors.Surface,
            border = BorderStroke(1.dp, FileManagerColors.CardBorder.copy(alpha = .6f)),
            shadowElevation = 0.dp,
        ) {
            IconButton(onClick = onOpenSettings) {
                Icon(
                    imageVector = Icons.Outlined.Settings,
                    contentDescription = "跳转到常用设置",
                    tint = FileManagerColors.TextSecondary,
                    modifier = Modifier.size(21.dp),
                )
            }
        }
    }
}

@Composable
internal fun ProfileSummaryCard(
    apiKeyConfigured: Boolean,
    displayName: String?,
    onAccountAction: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        onClick = onAccountAction,
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = FileManagerColors.Surface,
        border = BorderStroke(1.dp, FileManagerColors.CardBorder.copy(alpha = .6f)),
        shadowElevation = 0.dp,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            FileMateAppIcon(
                modifier = Modifier.size(56.dp),
                cornerRadius = 16.dp,
                contentDescription = "FileMate",
            )
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 14.dp),
            ) {
                Text(
                    text = displayName ?: "FileMate",
                    color = FileManagerColors.TextPrimary,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Surface(
                    modifier = Modifier.padding(top = 6.dp),
                    shape = RoundedCornerShape(6.dp),
                    color = if (apiKeyConfigured) FileManagerColors.PurpleSoft else FileManagerColors.RelevanceNeutralSoft,
                ) {
                    Text(
                        text = when {
                            displayName != null -> "账号已登录"
                            apiKeyConfigured -> "智能功能已配置"
                            else -> "当前访客模式"
                        },
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                        color = if (apiKeyConfigured) FileManagerColors.Purple else FileManagerColors.TextBody,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium,
                    )
                }
                Text(
                    text = when {
                        displayName != null -> "使用后端统一配置的 DeepSeek 服务"
                        apiKeyConfigured -> "DeepSeek 已安全配置"
                        else -> "登录后可使用服务器智能服务"
                    },
                    modifier = Modifier.padding(top = 6.dp),
                    color = FileManagerColors.TextMuted,
                    fontSize = 12.sp,
                )
            }
            Text(
                text = if (displayName == null) "登录" else "退出",
                color = FileManagerColors.Blue,
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium,
            )
            Icon(
                imageVector = Icons.AutoMirrored.Outlined.KeyboardArrowRight,
                contentDescription = null,
                tint = FileManagerColors.TextMuted,
                modifier = Modifier.size(21.dp),
            )
        }
    }
}

@Composable
internal fun StorageSummaryCard(
    storage: StorageSnapshot,
    indexedFileCount: Int,
    trashFileCount: Int,
    pendingFileCount: Int,
    modifier: Modifier = Modifier,
) {
    val percentage = (storage.usedFraction * 100f).toInt()
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = FileManagerColors.Surface,
        border = BorderStroke(1.dp, FileManagerColors.CardBorder.copy(alpha = .6f)),
        shadowElevation = 0.dp,
    ) {
        Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 15.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = "存储空间",
                    color = FileManagerColors.TextPrimary,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.SemiBold,
                )
                Spacer(Modifier.weight(1f))
                Text(
                    text = "已用 ${formatFileSize(storage.usedBytes)} / ${formatFileSize(storage.totalBytes)}",
                    color = FileManagerColors.TextBody,
                    fontSize = 11.sp,
                    maxLines = 1,
                )
                Text(
                    text = "$percentage%",
                    modifier = Modifier.padding(start = 9.dp),
                    color = FileManagerColors.Blue,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                )
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 12.dp)
                    .height(7.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .background(FileManagerColors.ProfileProgressTrack),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(storage.usedFraction)
                        .height(7.dp)
                        .background(FileManagerColors.Blue, RoundedCornerShape(4.dp)),
                )
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 16.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                StorageStat(
                    icon = Icons.Outlined.Description,
                    label = "已索引文件",
                    value = formatCount(indexedFileCount),
                    accent = FileManagerColors.Blue,
                    container = FileManagerColors.BlueSoft,
                    modifier = Modifier.weight(1f),
                )
                StorageDivider()
                StorageStat(
                    icon = Icons.Outlined.DeleteOutline,
                    label = "回收站",
                    value = formatCount(trashFileCount),
                    accent = FileManagerColors.ProfileGreen,
                    container = FileManagerColors.ProfileGreenSoft,
                    modifier = Modifier.weight(1f),
                )
                StorageDivider()
                StorageStat(
                    icon = Icons.Outlined.FolderOpen,
                    label = "待整理",
                    value = formatCount(pendingFileCount),
                    accent = FileManagerColors.Amber,
                    container = FileManagerColors.AmberSoft,
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

@Composable
private fun StorageStat(
    icon: ImageVector,
    label: String,
    value: String,
    accent: Color,
    container: Color,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            modifier = Modifier
                .size(36.dp)
                .background(container, RoundedCornerShape(10.dp)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size(20.dp))
        }
        Text(
            text = label,
            modifier = Modifier.padding(top = 7.dp),
            color = FileManagerColors.TextBody,
            fontSize = 11.sp,
            maxLines = 1,
        )
        Text(
            text = value,
            modifier = Modifier.padding(top = 1.dp),
            color = FileManagerColors.TextPrimary,
            fontSize = 18.sp,
            lineHeight = 22.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
        )
    }
}

@Composable
private fun StorageDivider() {
    Box(
        modifier = Modifier
            .padding(top = 8.dp)
            .width(1.dp)
            .height(58.dp)
            .background(FileManagerColors.ProfileGridLine),
    )
}

private fun formatCount(count: Int): String = NumberFormat.getIntegerInstance(Locale.CHINA).format(count)
