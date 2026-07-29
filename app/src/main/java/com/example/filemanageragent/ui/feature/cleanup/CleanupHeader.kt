package com.example.filemanageragent.ui.feature.cleanup

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.CleaningServices
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.filemanageragent.ui.feature.files.formatFileSize
import com.example.filemanageragent.ui.theme.FileManagerColors

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun CleanupTopBar(onBack: () -> Unit) {
    TopAppBar(
        modifier = Modifier.height(58.dp),
        title = {
            Column {
                Text(
                    text = "处理建议",
                    color = FileManagerColors.TextPrimary,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    text = "智能分析可优化的本机文件",
                    color = FileManagerColors.TextMuted,
                    fontSize = 11.sp,
                )
            }
        },
        navigationIcon = {
            IconButton(onClick = onBack) {
                Icon(
                    imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                    contentDescription = "返回",
                    tint = FileManagerColors.TextSecondary,
                )
            }
        },
        expandedHeight = 58.dp,
        windowInsets = WindowInsets(0.dp),
        colors = TopAppBarDefaults.topAppBarColors(containerColor = FileManagerColors.Background),
    )
}

internal enum class CleanupSection {
    Duplicates,
    LargeFiles,
}

@Composable
internal fun CleanupSectionSwitcher(
    selectedSection: CleanupSection,
    duplicateGroupCount: Int,
    largeFileCount: Int,
    onSectionSelected: (CleanupSection) -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .height(46.dp),
        shape = RoundedCornerShape(12.dp),
        color = Color.White,
        border = BorderStroke(1.dp, FileManagerColors.CardBorder.copy(alpha = .55f)),
        shadowElevation = 0.dp,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(3.dp),
        ) {
            CleanupSectionTab(
                selected = selectedSection == CleanupSection.Duplicates,
                label = "重复文件",
                count = duplicateGroupCount,
                icon = Icons.Outlined.CleaningServices,
                accent = FileManagerColors.Purple,
                selectedContainer = FileManagerColors.PurpleSoft,
                onClick = { onSectionSelected(CleanupSection.Duplicates) },
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight(),
            )
            CleanupSectionTab(
                selected = selectedSection == CleanupSection.LargeFiles,
                label = "大文件",
                count = largeFileCount,
                icon = Icons.Outlined.Description,
                accent = FileManagerColors.Amber,
                selectedContainer = FileManagerColors.AmberSoft,
                onClick = { onSectionSelected(CleanupSection.LargeFiles) },
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight(),
            )
        }
    }
}

@Composable
private fun CleanupSectionTab(
    selected: Boolean,
    label: String,
    count: Int,
    icon: ImageVector,
    accent: Color,
    selectedContainer: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        onClick = onClick,
        modifier = modifier,
        shape = RoundedCornerShape(9.dp),
        color = if (selected) selectedContainer else Color.Transparent,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (selected) accent else FileManagerColors.TextMuted,
                modifier = Modifier.size(18.dp),
            )
            Text(
                text = "$label $count",
                modifier = Modifier.padding(start = 7.dp),
                color = if (selected) accent else FileManagerColors.TextSecondary,
                fontSize = 12.sp,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                maxLines = 1,
            )
        }
    }
}

@Composable
internal fun CleanupSummaryCard(
    duplicateGroupCount: Int,
    reclaimableBytes: Long,
    largeFileCount: Int,
    hasDetectedDuplicates: Boolean,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = Color.White,
        border = BorderStroke(1.dp, FileManagerColors.CardBorder.copy(alpha = .6f)),
        shadowElevation = 0.dp,
    ) {
        Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 15.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(42.dp)
                        .background(FileManagerColors.BlueSoft, RoundedCornerShape(12.dp)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Outlined.AutoAwesome,
                        contentDescription = null,
                        tint = FileManagerColors.Blue,
                        modifier = Modifier.size(23.dp),
                    )
                }
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .padding(start = 12.dp),
                ) {
                    Text(
                        text = "智能清理概览",
                        color = FileManagerColors.TextPrimary,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        text = if (hasDetectedDuplicates) {
                            buildAnnotatedString {
                                append("预计可安全释放 ")
                                withStyle(SpanStyle(color = FileManagerColors.Blue, fontWeight = FontWeight.SemiBold)) {
                                    append(formatFileSize(reclaimableBytes))
                                }
                            }
                        } else {
                            buildAnnotatedString { append("完成重复文件检测后计算可释放空间") }
                        },
                        modifier = Modifier.padding(top = 3.dp),
                        color = FileManagerColors.TextBody,
                        fontSize = 12.sp,
                    )
                }
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 15.dp),
            ) {
                CleanupMetric(
                    label = "重复文件组",
                    value = if (hasDetectedDuplicates) duplicateGroupCount.toString() else "待检测",
                    accent = FileManagerColors.Purple,
                    modifier = Modifier.weight(1f),
                )
                CleanupMetricDivider()
                CleanupMetric(
                    label = "预计可释放",
                    value = if (hasDetectedDuplicates) formatFileSize(reclaimableBytes) else "--",
                    accent = FileManagerColors.Blue,
                    modifier = Modifier.weight(1f),
                )
                CleanupMetricDivider()
                CleanupMetric(
                    label = "大文件",
                    value = "$largeFileCount 个",
                    accent = FileManagerColors.Amber,
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

@Composable
private fun CleanupMetric(
    label: String,
    value: String,
    accent: Color,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = value,
            color = accent,
            fontSize = 15.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
        )
        Text(
            text = label,
            modifier = Modifier.padding(top = 3.dp),
            color = FileManagerColors.TextMuted,
            fontSize = 10.sp,
            maxLines = 1,
        )
    }
}

@Composable
private fun CleanupMetricDivider() {
    Box(
        modifier = Modifier
            .padding(horizontal = 5.dp)
            .size(width = 1.dp, height = 34.dp)
            .background(FileManagerColors.ResultDivider),
    )
}

@Composable
internal fun DuplicateScanCard(
    isDetecting: Boolean,
    hasDetected: Boolean,
    message: String?,
    onDetect: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = Color.White,
        border = BorderStroke(1.dp, FileManagerColors.CardBorder.copy(alpha = .6f)),
        shadowElevation = 0.dp,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 92.dp)
                .padding(horizontal = 14.dp, vertical = 13.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .background(FileManagerColors.PurpleSoft, RoundedCornerShape(11.dp)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = if (hasDetected && !isDetecting) Icons.Outlined.CheckCircle else Icons.Outlined.CleaningServices,
                    contentDescription = null,
                    tint = FileManagerColors.Purple,
                    modifier = Modifier.size(22.dp),
                )
            }
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 11.dp),
            ) {
                Text(
                    text = "重复文件精确检测",
                    color = FileManagerColors.TextPrimary,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    text = message ?: "先按大小筛选，再计算 SHA-256；不会自动删除文件。",
                    modifier = Modifier.padding(top = 3.dp),
                    color = if (message == null) FileManagerColors.TextMuted else FileManagerColors.Blue,
                    fontSize = 11.sp,
                    lineHeight = 15.sp,
                    maxLines = 2,
                )
            }
            if (isDetecting) {
                CircularProgressIndicator(
                    modifier = Modifier.size(25.dp),
                    strokeWidth = 2.5.dp,
                    color = FileManagerColors.Blue,
                )
            } else {
                Surface(
                    onClick = onDetect,
                    shape = RoundedCornerShape(10.dp),
                    color = FileManagerColors.BlueSoft,
                ) {
                    Text(
                        text = if (hasDetected) "重新检测" else "开始检测",
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        color = FileManagerColors.Blue,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}
