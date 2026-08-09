package com.example.filemanageragent.ui.feature.home

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.material.icons.automirrored.outlined.Label
import androidx.compose.material.icons.outlined.Android
import androidx.compose.material.icons.outlined.Archive
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.Movie
import androidx.compose.material.icons.outlined.MusicNote
import androidx.compose.material.icons.outlined.PictureAsPdf
import androidx.compose.material.icons.outlined.TableChart
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.filemanageragent.ui.theme.FileManagerColors

@Composable
internal fun FileCategorySection(
    state: HomeUiState,
    onOpenCategory: (String) -> Unit,
    onOpenCustomCategory: (String) -> Unit,
    onCreateCategory: () -> Unit,
    onDeleteCustomCategory: (HomeCustomCategory) -> Unit,
) {
    val builtInCategories = listOf(
        FileCategory("全部文件", "全部", state.totalFileCount, "全部已索引文件", Icons.Outlined.FolderOpen, FileManagerColors.Blue, FileManagerColors.BlueSoft),
        FileCategory("文档", "文档", state.categoryCounts["文档"] ?: 0, "PDF、DOCX、TXT", Icons.Outlined.Description, FileManagerColors.Blue, FileManagerColors.BlueSoft),
        FileCategory("图片", "图片", state.categoryCounts["图片"] ?: 0, "JPG、PNG、WEBP", Icons.Outlined.Image, FileManagerColors.Amber, FileManagerColors.AmberSoft),
        FileCategory("视频", "视频", state.categoryCounts["视频"] ?: 0, "MP4、MKV、MOV", Icons.Outlined.Movie, FileManagerColors.Purple, FileManagerColors.PurpleSoft),
        FileCategory("Word 文档", "Word 文档", state.categoryCounts["Word 文档"] ?: 0, "DOC、DOCX", Icons.Outlined.Description, FileManagerColors.Blue, FileManagerColors.BlueSoft),
        FileCategory("PDF", "PDF", state.categoryCounts["PDF"] ?: 0, "PDF 文档", Icons.Outlined.PictureAsPdf, FileManagerColors.Red, FileManagerColors.RedSoft),
        FileCategory("Excel 表格", "Excel 表格", state.categoryCounts["Excel 表格"] ?: 0, "XLS、XLSX", Icons.Outlined.TableChart, FileManagerColors.Mint, FileManagerColors.MintSoft),
        FileCategory("压缩包", "压缩包", state.categoryCounts["压缩包"] ?: 0, "ZIP、RAR、7Z", Icons.Outlined.Archive, FileManagerColors.Amber, FileManagerColors.AmberSoft),
        FileCategory("安装包", "安装包", state.categoryCounts["安装包"] ?: 0, "APK、XAPK", Icons.Outlined.Android, FileManagerColors.Mint, FileManagerColors.MintSoft),
        FileCategory("音频", "音频", state.categoryCounts["音频"] ?: 0, "MP3、WAV、FLAC", Icons.Outlined.MusicNote, FileManagerColors.Purple, FileManagerColors.PurpleSoft),
    )
    val customCategories = state.customCategories.map { category ->
        FileCategory(
            title = category.name,
            route = "",
            count = category.fileCount,
            subtitle = "虚拟分类 · 原文件不移动",
            icon = Icons.AutoMirrored.Outlined.Label,
            accent = FileManagerColors.Cyan,
            container = FileManagerColors.CyanSoft,
            customCategoryId = category.id,
        )
    }
    val categories = buildList {
        addAll(builtInCategories.take(2))
        addAll(customCategories)
        addAll(builtInCategories.drop(2))
    }

    Column(modifier = Modifier.padding(horizontal = HomeDimens.ScreenPadding)) {
        HomeSectionHeader(
            title = "文件分类",
            actionLabel = "新建分类",
            onAction = onCreateCategory,
        )
        Spacer(Modifier.height(HomeDimens.SectionHeaderGap))
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            categories.chunked(2).forEach { rowCategories ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    rowCategories.forEach { category ->
                        FileCategoryCard(
                            category = category,
                            onClick = {
                                when {
                                    category.customCategoryId != null -> onOpenCustomCategory(category.customCategoryId)
                                    else -> onOpenCategory(category.route)
                                }
                            },
                            onDelete = category.customCategoryId?.let { categoryId ->
                                {
                                    state.customCategories
                                        .firstOrNull { it.id == categoryId }
                                        ?.let(onDeleteCustomCategory)
                                }
                            },
                            modifier = Modifier.weight(1f),
                        )
                    }
                    if (rowCategories.size == 1) {
                        Spacer(modifier = Modifier.weight(1f))
                    }
                }
            }
        }
    }
}

@Composable
private fun FileCategoryCard(
    category: FileCategory,
    onClick: () -> Unit,
    onDelete: (() -> Unit)?,
    modifier: Modifier = Modifier,
) {
    val shape = RoundedCornerShape(HomeDimens.StandardCardRadius)
    var menuExpanded by remember(category.customCategoryId) { mutableStateOf(false) }
    Surface(
        modifier = modifier
            .heightIn(min = 116.dp)
            .border(HomeDimens.BorderWidth, FileManagerColors.CardBorder, shape)
            .clickable(onClick = onClick),
        color = MaterialTheme.colorScheme.surface,
        shape = shape,
    ) {
        Column(modifier = Modifier.padding(HomeDimens.CardPadding)) {
            Box(modifier = Modifier.fillMaxWidth()) {
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .background(category.container, RoundedCornerShape(10.dp)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = category.icon,
                        contentDescription = null,
                        tint = category.accent,
                        modifier = Modifier.size(20.dp),
                    )
                }
                if (onDelete != null) {
                    Box(modifier = Modifier.align(Alignment.TopEnd)) {
                        IconButton(
                            onClick = { menuExpanded = true },
                            modifier = Modifier.size(36.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.MoreVert,
                                contentDescription = "管理${category.title}分类",
                                tint = FileManagerColors.TextMuted,
                                modifier = Modifier.size(19.dp),
                            )
                        }
                        DropdownMenu(
                            expanded = menuExpanded,
                            onDismissRequest = { menuExpanded = false },
                        ) {
                            DropdownMenuItem(
                                text = { Text("删除分类") },
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Outlined.DeleteOutline,
                                        contentDescription = null,
                                    )
                                },
                                onClick = {
                                    menuExpanded = false
                                    onDelete()
                                },
                            )
                        }
                    }
                }
            }
            Text(
                text = category.title,
                color = FileManagerColors.TextSecondary,
                fontSize = 14.sp,
                lineHeight = 19.sp,
                fontWeight = FontWeight.Medium,
                modifier = Modifier.padding(top = 7.dp),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Row(verticalAlignment = Alignment.Bottom) {
                Text(
                    text = category.count.toString(),
                    color = FileManagerColors.TextPrimary,
                    fontSize = 19.sp,
                    lineHeight = 25.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                )
                Text(
                    text = " 个",
                    color = FileManagerColors.TextBody,
                    fontSize = 11.sp,
                    lineHeight = 16.sp,
                    modifier = Modifier.padding(bottom = 2.dp),
                )
            }
            Text(
                text = category.subtitle,
                color = FileManagerColors.TextMuted,
                fontSize = 11.sp,
                lineHeight = 15.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

private data class FileCategory(
    val title: String,
    val route: String,
    val count: Int,
    val subtitle: String,
    val icon: ImageVector,
    val accent: Color,
    val container: Color,
    val customCategoryId: String? = null,
)
