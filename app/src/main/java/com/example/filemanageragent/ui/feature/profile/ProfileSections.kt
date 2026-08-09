package com.example.filemanageragent.ui.feature.profile

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.filemanageragent.ui.FileMateMark
import com.example.filemanageragent.ui.feature.files.formatFileSize
import com.example.filemanageragent.ui.theme.FileManagerColors

internal data class ProfileSettingItem(
    val title: String,
    val description: String,
    val icon: ImageVector,
    val accent: Color,
    val container: Color,
    val brandMark: Boolean = false,
    val value: String? = null,
    val dangerous: Boolean = false,
    val onClick: () -> Unit,
)

@Composable
internal fun ProfileSettingsCard(
    title: String,
    items: List<ProfileSettingItem>,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = FileManagerColors.Surface,
        border = BorderStroke(1.dp, FileManagerColors.CardBorder.copy(alpha = .6f)),
        shadowElevation = 0.dp,
    ) {
        Column {
            Text(
                text = title,
                modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 13.dp, bottom = 10.dp),
                color = FileManagerColors.TextPrimary,
                fontSize = 17.sp,
                lineHeight = 21.sp,
                fontWeight = FontWeight.SemiBold,
            )
            HorizontalDivider(
                modifier = Modifier.padding(horizontal = 14.dp),
                color = FileManagerColors.ProfileGridLine,
            )
            items.forEachIndexed { index, item ->
                ProfileSettingRow(item)
                if (index != items.lastIndex) {
                    HorizontalDivider(
                        modifier = Modifier.padding(start = 58.dp, end = 14.dp),
                        color = FileManagerColors.ProfileGridLine,
                    )
                }
            }
        }
    }
}

@Composable
private fun ProfileSettingRow(item: ProfileSettingItem) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 62.dp)
            .clickable(onClickLabel = item.title, onClick = item.onClick)
            .padding(start = 14.dp, end = 10.dp, top = 9.dp, bottom = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(34.dp)
                .background(item.container, RoundedCornerShape(10.dp)),
            contentAlignment = Alignment.Center,
        ) {
            if (item.brandMark) {
                FileMateMark(modifier = Modifier.size(23.dp))
            } else {
                Icon(
                    imageVector = item.icon,
                    contentDescription = null,
                    tint = if (item.dangerous) FileManagerColors.Red else item.accent,
                    modifier = Modifier.size(19.dp),
                )
            }
        }
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(start = 11.dp),
        ) {
            Text(
                text = item.title,
                color = if (item.dangerous) FileManagerColors.Red else FileManagerColors.TextPrimary,
                fontSize = 14.sp,
                lineHeight = 18.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
            )
            if (item.description.isNotBlank()) {
                Text(
                    text = item.description,
                    modifier = Modifier.padding(top = 2.dp),
                    color = FileManagerColors.TextMuted,
                    fontSize = 11.sp,
                    lineHeight = 14.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        item.value?.let {
            Text(
                text = it,
                modifier = Modifier.padding(start = 6.dp),
                color = FileManagerColors.TextBody,
                fontSize = 11.sp,
                maxLines = 1,
            )
        }
        Icon(
            imageVector = Icons.AutoMirrored.Outlined.KeyboardArrowRight,
            contentDescription = null,
            tint = FileManagerColors.TextMuted,
            modifier = Modifier
                .padding(start = 4.dp)
                .size(20.dp),
        )
    }
}

@Composable
internal fun AgentSuggestionBanner(
    pendingFileCount: Int,
    pendingBytes: Long,
    onOpen: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = FileManagerColors.ProfileAgentBanner,
        border = BorderStroke(1.dp, FileManagerColors.ProfileAgentBorder.copy(alpha = .75f)),
        shadowElevation = 0.dp,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 76.dp)
                .padding(start = 12.dp, top = 10.dp, bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .background(FileManagerColors.Surface.copy(alpha = .9f), RoundedCornerShape(11.dp)),
                contentAlignment = Alignment.Center,
            ) {
                FileMateMark(modifier = Modifier.size(25.dp))
            }
            Text(
                text = buildAnnotatedString {
                    append("FileMate 建议：有 ")
                    withStyle(SpanStyle(color = FileManagerColors.Blue, fontWeight = FontWeight.SemiBold)) {
                        append(pendingFileCount.toString())
                    }
                    append(" 个待整理文件，共 ")
                    withStyle(SpanStyle(color = FileManagerColors.Blue, fontWeight = FontWeight.SemiBold)) {
                        append(formatFileSize(pendingBytes))
                    }
                },
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 10.dp),
                color = FileManagerColors.TextSecondary,
                fontSize = 12.sp,
                lineHeight = 17.sp,
            )
            Surface(
                onClick = onOpen,
                shape = RoundedCornerShape(16.dp),
                color = FileManagerColors.Blue,
            ) {
                Text(
                    text = "立即查看",
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                    color = FileManagerColors.OnAccent,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                )
            }
            IconButton(
                onClick = onDismiss,
                modifier = Modifier.size(34.dp),
            ) {
                Icon(
                    imageVector = Icons.Outlined.Close,
                    contentDescription = "关闭 FileMate 建议",
                    tint = FileManagerColors.TextMuted,
                    modifier = Modifier.size(18.dp),
                )
            }
        }
    }
}
