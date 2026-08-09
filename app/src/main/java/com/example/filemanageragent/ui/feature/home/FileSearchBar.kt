package com.example.filemanageragent.ui.feature.home

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.Search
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
import com.example.filemanageragent.ui.theme.FileManagerColors

@Composable
internal fun FileSearchBar(
    onOpenSearch: () -> Unit,
    onVoiceInput: () -> Unit,
    onOpenSmartSearch: () -> Unit,
) {
    val searchShape = RoundedCornerShape(10.dp)
    Surface(
        onClick = onOpenSearch,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = HomeDimens.ScreenPadding)
            .height(56.dp)
            .border(HomeDimens.BorderWidth, FileManagerColors.SearchBorder, searchShape),
        shape = searchShape,
        color = MaterialTheme.colorScheme.surface,
    ) {
        Row(
            modifier = Modifier.padding(start = 16.dp, end = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = Icons.Outlined.Search,
                contentDescription = null,
                tint = FileManagerColors.SearchPlaceholder,
                modifier = Modifier.size(21.dp),
            )
            Text(
                text = "搜索文件、类型或时间",
                modifier = Modifier.weight(1f).padding(start = 12.dp, end = 6.dp),
                color = FileManagerColors.SearchPlaceholder,
                fontSize = 15.sp,
                lineHeight = 21.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            IconButton(onClick = onVoiceInput, modifier = Modifier.size(36.dp)) {
                Icon(
                    imageVector = Icons.Outlined.Mic,
                    contentDescription = "语音搜索",
                    tint = FileManagerColors.Blue,
                    modifier = Modifier.size(21.dp),
                )
            }
            Surface(
                onClick = onOpenSmartSearch,
                modifier = Modifier.width(54.dp).height(36.dp),
                color = MaterialTheme.colorScheme.surfaceVariant,
                shape = RoundedCornerShape(8.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = "Agent",
                        modifier = Modifier.fillMaxWidth(),
                        color = FileManagerColors.TextBody,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                    )
                }
            }
        }
    }
}
