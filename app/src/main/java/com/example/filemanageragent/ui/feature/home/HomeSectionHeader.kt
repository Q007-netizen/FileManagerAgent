package com.example.filemanageragent.ui.feature.home

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.filemanageragent.ui.theme.FileManagerColors

@Composable
internal fun HomeSectionHeader(
    title: String,
    onAction: () -> Unit,
    modifier: Modifier = Modifier,
    actionLabel: String = "查看全部",
) {
    Row(modifier = modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(
            text = title,
            color = FileManagerColors.TextPrimary,
            fontSize = HomeDimens.SectionTitleSize,
            lineHeight = HomeDimens.SectionTitleLineHeight,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.weight(1f),
        )
        Row(
            modifier = Modifier
                .clickable(onClick = onAction)
                .padding(start = 8.dp, top = 4.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = actionLabel,
                color = FileManagerColors.SearchPlaceholder,
                fontSize = 12.sp,
                lineHeight = 17.sp,
            )
            Icon(
                imageVector = Icons.AutoMirrored.Outlined.KeyboardArrowRight,
                contentDescription = null,
                tint = FileManagerColors.SearchPlaceholder,
                modifier = Modifier.size(16.dp),
            )
        }
    }
}
