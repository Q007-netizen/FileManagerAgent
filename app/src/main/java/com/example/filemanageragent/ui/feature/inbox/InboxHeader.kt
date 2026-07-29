package com.example.filemanageragent.ui.feature.inbox

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.InsertDriveFile
import androidx.compose.material.icons.outlined.ArrowDropDown
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.MoveToInbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.filemanageragent.domain.model.IndexedFile
import com.example.filemanageragent.ui.theme.FileManagerColors

internal enum class InboxScope(val label: String) {
    ALL("全部文件"),
    PENDING("未处理文件"),
    PROCESSED("已处理文件"),
    TODAY("今天下载"),
    RECENT("最近 7 天"),
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun InboxTopBar(
    selectedScope: InboxScope,
    onSelectScope: (InboxScope) -> Unit,
    onBack: () -> Unit,
) {
    var menuExpanded by remember { mutableStateOf(false) }

    TopAppBar(
        modifier = Modifier.height(56.dp),
        title = {
            Box {
                Row(
                    modifier = Modifier
                        .clickable { menuExpanded = true }
                        .padding(vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "下载收件箱",
                        color = FileManagerColors.TextPrimary,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Icon(
                        imageVector = Icons.Outlined.ArrowDropDown,
                        contentDescription = "选择收件箱范围",
                        tint = FileManagerColors.OverviewTitle,
                        modifier = Modifier.size(18.dp),
                    )
                }
                DropdownMenu(
                    expanded = menuExpanded,
                    onDismissRequest = { menuExpanded = false },
                ) {
                    InboxScope.entries.forEach { scope ->
                        DropdownMenuItem(
                            text = { Text(scope.label) },
                            leadingIcon = if (scope == selectedScope) {
                                {
                                    Icon(
                                        imageVector = Icons.Outlined.CheckCircle,
                                        contentDescription = null,
                                        tint = FileManagerColors.Blue,
                                    )
                                }
                            } else null,
                            onClick = {
                                menuExpanded = false
                                onSelectScope(scope)
                            },
                        )
                    }
                }
            }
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
            Surface(
                onClick = {
                    onSelectScope(
                        if (selectedScope == InboxScope.PROCESSED) InboxScope.PENDING else InboxScope.PROCESSED,
                    )
                },
                shape = RoundedCornerShape(10.dp),
                color = Color.White,
                border = BorderStroke(1.dp, FileManagerColors.CardBorder),
                shadowElevation = 0.dp,
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = Icons.Outlined.CheckCircle,
                        contentDescription = null,
                        tint = FileManagerColors.TextBody,
                        modifier = Modifier.size(14.dp),
                    )
                    Text(
                        text = if (selectedScope == InboxScope.PROCESSED) "未处理" else "已处理",
                        modifier = Modifier.padding(start = 4.dp),
                        color = FileManagerColors.TextBody,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium,
                    )
                }
            }
            Spacer(Modifier.width(8.dp))
        },
        windowInsets = WindowInsets(0.dp),
        colors = TopAppBarDefaults.topAppBarColors(containerColor = FileManagerColors.Background),
    )
}

@Composable
internal fun InboxSuggestionCard(
    pendingFiles: List<IndexedFile>,
    onViewSuggestions: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val shape = RoundedCornerShape(20.dp)
    val suggestion = remember(pendingFiles) { buildInboxSuggestion(pendingFiles) }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(120.dp)
            .background(
                brush = Brush.horizontalGradient(
                    colors = listOf(Color.White, FileManagerColors.InboxSuggestionEnd),
                ),
                shape = shape,
            )
            .border(1.dp, FileManagerColors.InboxSuggestionBorder, shape)
            .padding(start = 16.dp, end = 12.dp, top = 14.dp, bottom = 13.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight(),
        ) {
            Text(
                text = buildAnnotatedString {
                    append("检测到 ")
                    withStyle(SpanStyle(color = FileManagerColors.Blue, fontWeight = FontWeight.SemiBold)) {
                        append(pendingFiles.size.toString())
                    }
                    append(" 个待整理文件")
                },
                color = FileManagerColors.TextPrimary,
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
            )
            Text(
                text = suggestion,
                modifier = Modifier.padding(top = 5.dp),
                color = FileManagerColors.SearchPlaceholder,
                fontSize = 11.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.weight(1f))
            Surface(
                onClick = onViewSuggestions,
                modifier = Modifier.height(32.dp),
                shape = RoundedCornerShape(10.dp),
                color = Color.White,
                border = BorderStroke(1.dp, FileManagerColors.InboxSuggestionButtonBorder),
                shadowElevation = 0.dp,
            ) {
                Box(
                    modifier = Modifier.padding(horizontal = 14.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = "查看建议",
                        color = FileManagerColors.Blue,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                    )
                }
            }
        }
        InboxIllustration()
    }
}

@Composable
private fun InboxIllustration() {
    Box(
        modifier = Modifier
            .width(86.dp)
            .fillMaxHeight(),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .size(74.dp)
                .background(FileManagerColors.BlueSoft.copy(alpha = .7f), RoundedCornerShape(24.dp)),
        )
        Surface(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(top = 10.dp, end = 4.dp)
                .size(32.dp),
            shape = RoundedCornerShape(10.dp),
            color = FileManagerColors.PurpleSoft,
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = Icons.AutoMirrored.Outlined.InsertDriveFile,
                    contentDescription = null,
                    tint = FileManagerColors.Purple,
                    modifier = Modifier.size(18.dp),
                )
            }
        }
        Surface(
            modifier = Modifier.size(55.dp),
            shape = RoundedCornerShape(16.dp),
            color = FileManagerColors.Blue,
            shadowElevation = 2.dp,
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = Icons.Outlined.MoveToInbox,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(29.dp),
                )
            }
        }
    }
}

internal fun buildInboxSuggestion(files: List<IndexedFile>): String {
    val suggestedCategories = files
        .mapNotNull { file -> file.category?.takeIf { category -> category.isNotBlank() } }
        .groupingBy { it }
        .eachCount()
        .entries
        .sortedByDescending { it.value }
        .take(2)
        .map { it.key }
    return if (suggestedCategories.isEmpty()) {
        "可以打开、移动、收藏或稍后处理"
    } else {
        "建议归类到 ${suggestedCategories.joinToString(" / ")}"
    }
}
