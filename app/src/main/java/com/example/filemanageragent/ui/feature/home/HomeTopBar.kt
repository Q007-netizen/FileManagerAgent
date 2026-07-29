package com.example.filemanageragent.ui.feature.home

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Menu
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
import com.example.filemanageragent.ui.FileMateAppIcon
import com.example.filemanageragent.ui.theme.FileManagerColors

@Composable
internal fun HomeTopBar(onOpenMenu: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 72.dp)
            .padding(horizontal = HomeDimens.ScreenPadding),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        FileMateAppIcon(
            modifier = Modifier.size(44.dp),
            cornerRadius = 13.dp,
            contentDescription = "FileMate",
        )
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = "FileMate",
                color = FileManagerColors.TextPrimary,
                fontSize = 22.sp,
                lineHeight = 28.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = "AI 文件助手",
                color = FileManagerColors.TextSubtle,
                fontSize = 12.sp,
                lineHeight = 17.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Surface(
            modifier = Modifier.border(
                HomeDimens.BorderWidth,
                FileManagerColors.MenuBorder,
                RoundedCornerShape(12.dp),
            ),
            color = MaterialTheme.colorScheme.surface,
            shape = RoundedCornerShape(12.dp),
        ) {
            IconButton(onClick = onOpenMenu, modifier = Modifier.size(40.dp)) {
                Icon(
                    imageVector = Icons.Outlined.Menu,
                    contentDescription = "打开我的页面",
                    tint = FileManagerColors.MenuIcon,
                    modifier = Modifier.size(21.dp),
                )
            }
        }
    }
}
