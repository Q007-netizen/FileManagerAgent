package com.example.filemanageragent.ui.feature.files

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Android
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.automirrored.outlined.InsertDriveFile
import androidx.compose.material.icons.outlined.Movie
import androidx.compose.material.icons.outlined.MusicNote
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.filemanageragent.domain.model.IndexedFile
import com.example.filemanageragent.ui.theme.FileManagerColors
import com.example.filemanageragent.ui.feature.preview.previewActionLabel
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun FileListItem(
    file: IndexedFile,
    onOpen: () -> Unit,
    onShare: () -> Unit,
    onToggleFavorite: () -> Unit,
    onDetails: () -> Unit,
    modifier: Modifier = Modifier,
    isSelectionMode: Boolean = false,
    isSelected: Boolean = false,
    isSingleSelection: Boolean = false,
    selectionEnabled: Boolean = true,
    onSelectionToggle: () -> Unit = {},
    onAddToChat: (() -> Unit)? = null,
) {
    val cardShape = RoundedCornerShape(18.dp)
    Card(
        modifier = modifier
            .fillMaxWidth()
            .border(
                width = if (isSelectionMode && isSelected) 2.dp else 1.dp,
                color = if (isSelectionMode && isSelected) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.outlineVariant
                },
                shape = cardShape,
            )
            .clickable(enabled = !isSelectionMode || selectionEnabled) {
                if (isSelectionMode) onSelectionToggle() else onOpen()
            },
        shape = cardShape,
        colors = CardDefaults.cardColors(
            containerColor = if (isSelectionMode && isSelected) {
                MaterialTheme.colorScheme.secondaryContainer
            } else {
                MaterialTheme.colorScheme.surface
            },
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(start = 14.dp, top = 13.dp, bottom = 11.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            FileTypeBadge(fileName = file.displayName, category = file.category)
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    file.displayName,
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    "${file.category ?: "其他"}  ·  ${formatFileSize(file.sizeBytes)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                )
                Text(
                    fileDateFormat.format(Date(file.modifiedAtMillis)),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = .8f),
                )
            }
            if (isSelectionMode) {
                if (isSingleSelection) {
                    RadioButton(
                        selected = isSelected,
                        onClick = onSelectionToggle,
                        enabled = selectionEnabled,
                    )
                } else {
                    Checkbox(
                        checked = isSelected,
                        onCheckedChange = { onSelectionToggle() },
                        enabled = selectionEnabled,
                    )
                }
            } else {
                if (onAddToChat != null) {
                    IconButton(onClick = onAddToChat) {
                        Icon(Icons.Outlined.Add, contentDescription = "添加 ${file.displayName} 到聊天")
                    }
                }
                IconButton(onClick = onDetails) {
                    Icon(Icons.Outlined.Info, contentDescription = "查看 ${file.displayName} 详情", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        if (!isSelectionMode) {
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Row(modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp)) {
                TextButton(onClick = onOpen, modifier = Modifier.weight(1f)) {
                    Text(previewActionLabel(file), maxLines = 1)
                }
                TextButton(onClick = onShare, modifier = Modifier.weight(1f)) {
                    Icon(Icons.Outlined.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                    Text("分享", modifier = Modifier.padding(start = 5.dp), maxLines = 1)
                }
                TextButton(onClick = onToggleFavorite, modifier = Modifier.weight(1f)) {
                    Icon(
                        imageVector = if (file.isFavorite) Icons.Rounded.Star else Icons.Outlined.StarBorder,
                        contentDescription = null,
                        modifier = Modifier.size(17.dp),
                        tint = if (file.isFavorite) FileManagerColors.Amber else MaterialTheme.colorScheme.primary,
                    )
                    Text(if (file.isFavorite) "已收藏" else "收藏", modifier = Modifier.padding(start = 5.dp), maxLines = 1)
                }
            }
        }
    }
}

@Composable
fun FileTypeBadge(fileName: String, modifier: Modifier = Modifier, category: String? = null) {
    val style = fileTypeStyle(fileName, category)
    Box(
        modifier = modifier.size(46.dp).background(style.container, RoundedCornerShape(14.dp)),
        contentAlignment = Alignment.Center,
    ) {
        if (style.label != null) {
            Box(
                modifier = Modifier
                    .width(29.dp)
                    .height(35.dp)
                    .background(style.accent, RoundedCornerShape(7.dp)),
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .size(9.dp)
                        .background(FileManagerColors.OnAccent.copy(alpha = .36f), RoundedCornerShape(bottomStart = 5.dp, topEnd = 7.dp)),
                )
                Text(
                    text = style.label,
                    color = FileManagerColors.OnAccent,
                    fontWeight = FontWeight.Bold,
                    fontSize = when {
                        style.label.length <= 1 -> 14.sp
                        style.label.length == 2 -> 10.sp
                        else -> 7.sp
                    },
                    maxLines = 1,
                )
            }
        } else {
            Box(
                modifier = Modifier
                    .width(29.dp)
                    .height(35.dp)
                    .background(style.accent, RoundedCornerShape(7.dp)),
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .size(9.dp)
                        .background(FileManagerColors.OnAccent.copy(alpha = .36f), RoundedCornerShape(bottomStart = 5.dp, topEnd = 7.dp)),
                )
                Icon(
                    imageVector = requireNotNull(style.icon),
                    contentDescription = null,
                    tint = FileManagerColors.OnAccent,
                    modifier = Modifier.size(19.dp),
                )
            }
        }
    }
}

private data class FileTypeStyle(
    val icon: ImageVector?,
    val label: String?,
    val accent: Color,
    val container: Color,
)

private fun labeledFileType(label: String, accent: Color, container: Color) =
    FileTypeStyle(icon = null, label = label, accent = accent, container = container)

private fun illustratedFileType(icon: ImageVector, accent: Color, container: Color) =
    FileTypeStyle(icon = icon, label = null, accent = accent, container = container)

@Composable
private fun fileTypeStyle(fileName: String, category: String?): FileTypeStyle {
    val extension = fileName.substringAfterLast('.', "").lowercase(Locale.ROOT)
    return when (extension) {
        "pdf" -> labeledFileType("PDF", FileManagerColors.PdfRed, FileManagerColors.PdfRedSoft)
        "doc", "docx", "odt" -> labeledFileType("W", FileManagerColors.Blue, FileManagerColors.BlueSoft)
        "xls", "xlsx", "csv", "ods" -> labeledFileType("X", FileManagerColors.Mint, FileManagerColors.MintSoft)
        "ppt", "pptx", "odp" -> labeledFileType("P", FileManagerColors.Orange, FileManagerColors.OrangeSoft)
        "txt", "md", "rtf" -> labeledFileType("TXT", FileManagerColors.Slate, FileManagerColors.RelevanceNeutralSoft)
        "zip", "rar", "7z", "tar", "gz" -> labeledFileType("ZIP", FileManagerColors.Orange, FileManagerColors.OrangeSoft)
        "exe", "msi" -> labeledFileType("EXE", FileManagerColors.Blue, FileManagerColors.BlueSoft)
        "apk", "xapk", "apks" -> illustratedFileType(Icons.Outlined.Android, FileManagerColors.Mint, FileManagerColors.MintSoft)
        "epub", "mobi", "azw", "azw3" -> labeledFileType("BOOK", FileManagerColors.Purple, FileManagerColors.PurpleSoft)
        "java", "kt", "xml", "json", "sql", "yaml", "yml", "html", "css", "js", "ts", "py" ->
            labeledFileType("</>", FileManagerColors.Purple, FileManagerColors.PurpleSoft)
        "jpg", "jpeg", "png", "gif", "webp", "heic", "bmp", "svg" ->
            illustratedFileType(Icons.Outlined.Image, FileManagerColors.Purple, FileManagerColors.PurpleSoft)
        "mp4", "mkv", "mov", "avi", "webm", "3gp" ->
            illustratedFileType(Icons.Outlined.Movie, FileManagerColors.Pink, FileManagerColors.PinkSoft)
        "mp3", "wav", "flac", "aac", "m4a", "ogg" ->
            illustratedFileType(Icons.Outlined.MusicNote, FileManagerColors.Cyan, FileManagerColors.CyanSoft)
        else -> when (category) {
            "PDF" -> labeledFileType("PDF", FileManagerColors.PdfRed, FileManagerColors.PdfRedSoft)
            "Word 文档" -> labeledFileType("W", FileManagerColors.Blue, FileManagerColors.BlueSoft)
            "Excel 表格" -> labeledFileType("X", FileManagerColors.Mint, FileManagerColors.MintSoft)
            "PPT 演示" -> labeledFileType("P", FileManagerColors.Orange, FileManagerColors.OrangeSoft)
            "文本文档", "文档" -> labeledFileType("TXT", FileManagerColors.Slate, FileManagerColors.RelevanceNeutralSoft)
            "压缩包" -> labeledFileType("ZIP", FileManagerColors.Orange, FileManagerColors.OrangeSoft)
            "安装包" -> illustratedFileType(Icons.Outlined.Android, FileManagerColors.Mint, FileManagerColors.MintSoft)
            "图片" -> illustratedFileType(Icons.Outlined.Image, FileManagerColors.Purple, FileManagerColors.PurpleSoft)
            "视频" -> illustratedFileType(Icons.Outlined.Movie, FileManagerColors.Pink, FileManagerColors.PinkSoft)
            "音频" -> illustratedFileType(Icons.Outlined.MusicNote, FileManagerColors.Cyan, FileManagerColors.CyanSoft)
            "代码文件", "代码与文本" -> labeledFileType("</>", FileManagerColors.Purple, FileManagerColors.PurpleSoft)
            else -> illustratedFileType(Icons.AutoMirrored.Outlined.InsertDriveFile, FileManagerColors.Slate, FileManagerColors.RelevanceNeutralSoft)
        }
    }
}

private val fileDateFormat = SimpleDateFormat("yyyy-MM-dd  HH:mm", Locale.CHINA)
