package com.example.filemanageragent.ui.feature.timeline

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.FilterAlt
import androidx.compose.material3.Button
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.filemanageragent.ui.theme.FileManagerColors

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun TimelineTopBar(
    hasActiveFilters: Boolean,
    onBack: () -> Unit,
    onOpenFilters: () -> Unit,
) {
    CenterAlignedTopAppBar(
        modifier = Modifier.height(56.dp),
        title = {
            Text(
                text = "文件活动时间线",
                color = FileManagerColors.TextPrimary,
                fontSize = 18.sp,
                fontWeight = FontWeight.SemiBold,
            )
        },
        navigationIcon = {
            IconButton(onClick = onBack) {
                Icon(
                    imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                    contentDescription = "返回",
                    tint = FileManagerColors.TextPrimary,
                    modifier = Modifier.size(22.dp),
                )
            }
        },
        actions = {
            Box {
                IconButton(onClick = onOpenFilters) {
                    Icon(
                        imageVector = Icons.Outlined.FilterAlt,
                        contentDescription = "筛选文件活动",
                        tint = FileManagerColors.TextSecondary,
                        modifier = Modifier.size(21.dp),
                    )
                }
                if (hasActiveFilters) {
                    Surface(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(top = 8.dp, end = 8.dp)
                            .size(7.dp),
                        shape = RoundedCornerShape(50),
                        color = FileManagerColors.Blue,
                    ) {}
                }
            }
        },
        windowInsets = WindowInsets(0.dp),
        colors = TopAppBarDefaults.centerAlignedTopAppBarColors(
            containerColor = FileManagerColors.Background,
        ),
    )
}

@Composable
internal fun TimelineFilterBar(
    filters: List<String>,
    selectedFilter: String,
    onSelectFilter: (String) -> Unit,
) {
    LazyRow(
        modifier = Modifier
            .fillMaxWidth()
            .height(46.dp),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        items(filters, key = { it }) { filter ->
            val selected = selectedFilter == filter
            Surface(
                onClick = { onSelectFilter(filter) },
                modifier = Modifier.height(34.dp),
                shape = RoundedCornerShape(17.dp),
                color = Color.White,
                border = BorderStroke(
                    width = if (selected) 1.5.dp else 1.dp,
                    color = if (selected) FileManagerColors.Blue else FileManagerColors.CardBorder,
                ),
                shadowElevation = if (selected) 1.dp else 0.dp,
            ) {
                Box(
                    modifier = Modifier.padding(horizontal = 16.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = filter,
                        color = if (selected) FileManagerColors.Blue else FileManagerColors.SearchPlaceholder,
                        fontSize = 12.sp,
                        fontWeight = if (selected) FontWeight.Medium else FontWeight.Normal,
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun TimelineFilterSheet(
    currentFilter: TimelineAdvancedFilter,
    onDismiss: () -> Unit,
    onApply: (TimelineAdvancedFilter) -> Unit,
) {
    var draft by remember(currentFilter) { mutableStateOf(currentFilter) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = Color.White,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(bottom = 16.dp),
        ) {
            Text(
                text = "筛选文件活动",
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 6.dp),
                color = FileManagerColors.TextPrimary,
                fontSize = 18.sp,
                fontWeight = FontWeight.SemiBold,
            )
            TimelineFilterOptionRow(
                title = "时间范围",
                options = timelineTimeRanges,
                selected = draft.timeRange,
                onSelect = { draft = draft.copy(timeRange = it) },
            )
            TimelineFilterOptionRow(
                title = "文件类型",
                options = timelineFileTypes,
                selected = draft.fileType,
                onSelect = { draft = draft.copy(fileType = it) },
            )
            TimelineFilterOptionRow(
                title = "操作类型",
                options = timelineOperationTypes,
                selected = draft.operationType,
                onSelect = { draft = draft.copy(operationType = it) },
            )
            TimelineFilterOptionRow(
                title = "文件来源",
                options = timelineSources,
                selected = draft.source,
                onSelect = { draft = draft.copy(source = it) },
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "仅显示 Agent 操作",
                        color = FileManagerColors.TextSecondary,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Medium,
                    )
                    Text(
                        text = "只查看由智能整理产生的活动",
                        color = FileManagerColors.TextMuted,
                        fontSize = 11.sp,
                    )
                }
                Switch(
                    checked = draft.agentOnly,
                    onCheckedChange = { draft = draft.copy(agentOnly = it) },
                )
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TextButton(
                    onClick = { draft = TimelineAdvancedFilter() },
                    modifier = Modifier.weight(1f),
                ) {
                    Text("重置")
                }
                Button(
                    onClick = { onApply(draft) },
                    modifier = Modifier.weight(2f),
                    shape = RoundedCornerShape(14.dp),
                ) {
                    Text("应用筛选")
                }
            }
        }
    }
}

@Composable
private fun TimelineFilterOptionRow(
    title: String,
    options: List<String>,
    selected: String,
    onSelect: (String) -> Unit,
) {
    Column(modifier = Modifier.padding(top = 10.dp)) {
        Text(
            text = title,
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp),
            color = FileManagerColors.TextBody,
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium,
        )
        LazyRow(
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            items(options, key = { it }) { option ->
                val isSelected = selected == option
                Surface(
                    onClick = { onSelect(option) },
                    shape = RoundedCornerShape(15.dp),
                    color = if (isSelected) FileManagerColors.BlueSoft else Color.White,
                    border = BorderStroke(
                        1.dp,
                        if (isSelected) FileManagerColors.Blue.copy(alpha = .45f) else FileManagerColors.CardBorder,
                    ),
                ) {
                    Text(
                        text = option,
                        modifier = Modifier.padding(horizontal = 13.dp, vertical = 7.dp),
                        color = if (isSelected) FileManagerColors.Blue else FileManagerColors.TextBody,
                        fontSize = 12.sp,
                    )
                }
            }
        }
    }
}

private val timelineTimeRanges = listOf("全部时间", "今天", "近 7 天", "近 30 天")
private val timelineFileTypes = listOf("全部类型", "文档", "图片", "安装包", "压缩包", "音视频")
private val timelineOperationTypes = listOf("全部操作", "新增", "修改", "打开", "移动", "回收站", "收藏")
private val timelineSources = listOf("全部来源", "扫描发现", "手动操作", "下载收件箱", "FileMate", "Agent")
