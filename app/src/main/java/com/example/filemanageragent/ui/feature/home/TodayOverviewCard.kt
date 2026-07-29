package com.example.filemanageragent.ui.feature.home

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.filemanageragent.ui.theme.FileManagerColors

@Composable
internal fun TodayOverviewCard(
    state: HomeUiState,
    onOpenDetails: () -> Unit,
) {
    val shape = RoundedCornerShape(HomeDimens.OverviewCardRadius)
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = HomeDimens.ScreenPadding)
            .heightIn(min = 182.dp)
            .clip(shape)
            .background(
                Brush.verticalGradient(
                    listOf(androidx.compose.ui.graphics.Color.White, FileManagerColors.BlueCard),
                )
            )
            .border(HomeDimens.BorderWidth, FileManagerColors.CardBorder, shape),
    ) {
        Column(modifier = Modifier.padding(horizontal = 17.dp, vertical = 15.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = "今日文件",
                    color = FileManagerColors.OverviewTitle,
                    fontSize = 14.sp,
                    lineHeight = 20.sp,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier.weight(1f),
                )
                Row(
                    modifier = Modifier.clickable(onClick = onOpenDetails).padding(start = 8.dp, top = 3.dp, bottom = 3.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("查看详情", color = FileManagerColors.Blue, fontSize = 12.sp, lineHeight = 17.sp)
                    Icon(
                        imageVector = Icons.AutoMirrored.Outlined.KeyboardArrowRight,
                        contentDescription = null,
                        tint = FileManagerColors.Blue,
                        modifier = Modifier.size(16.dp),
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                OverviewMetric(
                    label = "新增文件",
                    value = state.todayFileCount.toString(),
                    suffix = " 个",
                    modifier = Modifier.weight(1f),
                )
                Box(modifier = Modifier.width(1.dp).height(38.dp).background(FileManagerColors.Divider))
                OverviewMetric(
                    label = "新增空间",
                    value = state.todaySize,
                    suffix = "",
                    modifier = Modifier.weight(1f).padding(start = 16.dp),
                )
            }

            Text(
                text = if (state.hasManagedDirectories) {
                    "已索引 ${state.totalFileCount} 个文件 · 首次导入不计入新增"
                } else {
                    "授权全部文件访问后，将自动建立本机文件索引"
                },
                color = FileManagerColors.TextSubtle,
                fontSize = 12.sp,
                lineHeight = 17.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = 4.dp),
            )
            Spacer(Modifier.height(4.dp))
            HomeActivityChart(state.chartValues)
        }
    }
}

@Composable
private fun OverviewMetric(
    label: String,
    value: String,
    suffix: String,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier) {
        Text(
            text = label,
            color = FileManagerColors.TextSubtle,
            fontSize = 12.sp,
            lineHeight = 16.sp,
        )
        Row(verticalAlignment = Alignment.Bottom) {
            Text(
                text = value,
                color = FileManagerColors.Blue,
                fontSize = 22.sp,
                lineHeight = 28.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (suffix.isNotEmpty()) {
                Text(
                    text = suffix,
                    color = FileManagerColors.TextSecondary,
                    fontSize = 12.sp,
                    lineHeight = 18.sp,
                    modifier = Modifier.padding(bottom = 2.dp),
                )
            }
        }
    }
}
