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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CleaningServices
import androidx.compose.material3.Icon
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
import com.example.filemanageragent.ui.theme.FileManagerColors

@Composable
internal fun CleanupSuggestionSection(
    suggestions: List<HomeSuggestion>,
    onOpenAll: () -> Unit,
    onOpenSuggestion: (HomeSuggestion) -> Unit,
) {
    val selectedSuggestion = suggestions.firstOrNull { it.count > 0 }
        ?: suggestions.firstOrNull { it.detectionPending }
        ?: suggestions.firstOrNull()
    val title = selectedSuggestion?.let(::cleanupTitle) ?: "正在分析可整理文件"
    val description = selectedSuggestion?.let(::cleanupDescription)
        ?: "完成文件扫描后会在这里提供整理建议"
    val openSuggestion = {
        selectedSuggestion?.let(onOpenSuggestion) ?: onOpenAll()
    }

    Column(modifier = Modifier.padding(horizontal = HomeDimens.ScreenPadding)) {
        HomeSectionHeader(title = "整理建议", onAction = onOpenAll)
        Spacer(Modifier.height(HomeDimens.SectionHeaderGap))
        val shape = RoundedCornerShape(HomeDimens.StandardCardRadius)
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 90.dp)
                .border(HomeDimens.BorderWidth, FileManagerColors.CardBorder, shape)
                .clickable(onClick = openSuggestion),
            color = MaterialTheme.colorScheme.surface,
            shape = shape,
        ) {
            Row(
                modifier = Modifier.padding(HomeDimens.CardPadding),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .background(FileManagerColors.CleanupIconSoft, RoundedCornerShape(12.dp)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Outlined.CleaningServices,
                        contentDescription = null,
                        tint = FileManagerColors.Blue,
                        modifier = Modifier.size(21.dp),
                    )
                }
                Column(modifier = Modifier.weight(1f).padding(horizontal = 12.dp)) {
                    Text(
                        text = title,
                        color = FileManagerColors.TextSecondary,
                        fontSize = 14.sp,
                        lineHeight = 19.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = description,
                        color = FileManagerColors.TextMuted,
                        fontSize = 12.sp,
                        lineHeight = 17.sp,
                        modifier = Modifier.padding(top = 3.dp),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Surface(
                    onClick = openSuggestion,
                    color = FileManagerColors.BlueSoft,
                    shape = RoundedCornerShape(10.dp),
                ) {
                    Text(
                        text = "查看",
                        color = FileManagerColors.Blue,
                        fontSize = 12.sp,
                        lineHeight = 16.sp,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                    )
                }
            }
        }
    }
}

private fun cleanupTitle(suggestion: HomeSuggestion): String = when (suggestion.tone) {
    SuggestionTone.Installers -> "发现 ${suggestion.count} 个旧安装包"
    SuggestionTone.Duplicates -> if (suggestion.detectionPending) "检测重复文件" else "发现 ${suggestion.count} 个重复文件"
    SuggestionTone.LargeFiles -> "发现 ${suggestion.count} 个大文件"
}

private fun cleanupDescription(suggestion: HomeSuggestion): String =
    if (suggestion.detectionPending) {
        "完成检测后显示预计可释放的存储空间"
    } else {
        "预计可以释放 ${suggestion.size} 空间"
}
