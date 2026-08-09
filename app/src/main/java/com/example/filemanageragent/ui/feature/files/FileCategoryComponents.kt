package com.example.filemanageragent.ui.feature.files

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.filemanageragent.domain.model.IndexedFile
import com.example.filemanageragent.ui.theme.FileManagerColors

const val ALL_FILE_CATEGORY = "全部"
const val DOCUMENT_FILE_CATEGORY = "文档"

/** The categories presented to users on the home screen and in the agent attachment picker. */
val attachmentCategoryOrder = listOf(
    ALL_FILE_CATEGORY,
    DOCUMENT_FILE_CATEGORY,
    "图片",
    "视频",
    "Word 文档",
    "PDF",
    "Excel 表格",
    "压缩包",
    "安装包",
    "音频",
)

private val documentCategories = setOf("PDF", "Word 文档", "Excel 表格", "PPT 演示", "文本文档", "文档")
private val categoryOrder = listOf(
    "PDF",
    "Word 文档",
    "Excel 表格",
    "PPT 演示",
    "文本文档",
    "文档",
    "图片",
    "视频",
    "音频",
    "压缩包",
    "安装包",
    "代码文件",
    "其他",
)

data class FileCategorySection(
    val category: String,
    val files: List<IndexedFile>,
)

fun normalizedFileCategory(file: IndexedFile): String = when (val category = file.category) {
    "代码与文本" -> "代码文件"
    in categoryOrder -> category.orEmpty()
    else -> "其他"
}

fun availableFileCategories(files: List<IndexedFile>): List<Pair<String, Int>> {
    val counts = files.groupingBy(::normalizedFileCategory).eachCount()
    return buildList {
        add(ALL_FILE_CATEGORY to files.size)
        val documentCount = documentCategories.sumOf { counts[it] ?: 0 }
        if (documentCount > 0) add(DOCUMENT_FILE_CATEGORY to documentCount)
        categoryOrder.filterNot { it == DOCUMENT_FILE_CATEGORY }.forEach { category ->
            counts[category]?.let { add(category to it) }
        }
    }
}

fun attachmentFileCategories(files: List<IndexedFile>): List<Pair<String, Int>> {
    val categoryCounts = files.groupingBy(::normalizedFileCategory).eachCount()
    val documentCount = documentCategories.sumOf { categoryCounts[it] ?: 0 }
    return attachmentCategoryOrder.map { category ->
        category to when (category) {
            ALL_FILE_CATEGORY -> files.size
            DOCUMENT_FILE_CATEGORY -> documentCount
            else -> categoryCounts[category].orZero()
        }
    }
}

private fun Int?.orZero(): Int = this ?: 0

fun filesForCategory(files: List<IndexedFile>, selectedCategory: String): List<IndexedFile> =
    when (selectedCategory) {
        ALL_FILE_CATEGORY -> files
        DOCUMENT_FILE_CATEGORY -> files.filter { normalizedFileCategory(it) in documentCategories }
        else -> files.filter { normalizedFileCategory(it) == selectedCategory }
    }

fun fileCategorySections(files: List<IndexedFile>, selectedCategory: String): List<FileCategorySection> {
    val visible = filesForCategory(files, selectedCategory)
    val grouped = visible.groupBy(::normalizedFileCategory)
    return categoryOrder.mapNotNull { category ->
        grouped[category]?.takeIf { it.isNotEmpty() }?.let { FileCategorySection(category, it) }
    }
}

@Composable
fun FileCategoryFilter(
    files: List<IndexedFile>,
    selectedCategory: String,
    onSelected: (String) -> Unit,
    horizontalPadding: Dp = 16.dp,
) {
    val categories = remember(files) { availableFileCategories(files) }
    LazyRow(
        contentPadding = PaddingValues(horizontal = horizontalPadding, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        items(categories, key = { it.first }) { (category, count) ->
            val selected = category == selectedCategory
            FilterChip(
                selected = selected,
                onClick = { onSelected(category) },
                label = { Text("$category $count") },
                shape = RoundedCornerShape(12.dp),
                colors = FilterChipDefaults.filterChipColors(
                    containerColor = MaterialTheme.colorScheme.surface,
                    selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                    selectedLabelColor = MaterialTheme.colorScheme.primary,
                ),
                border = FilterChipDefaults.filterChipBorder(
                    enabled = true,
                    selected = selected,
                    borderColor = MaterialTheme.colorScheme.outlineVariant,
                    selectedBorderColor = MaterialTheme.colorScheme.primary.copy(alpha = .28f),
                ),
            )
        }
    }
}

@Composable
fun FileCategoryHeader(category: String, count: Int, modifier: Modifier = Modifier) {
    val accent = categoryAccent(category)
    Row(
        modifier = modifier.fillMaxWidth().padding(top = 10.dp, bottom = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(category, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
        Surface(color = accent.copy(alpha = .12f), shape = RoundedCornerShape(8.dp)) {
            Text(
                "$count 个文件",
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                style = MaterialTheme.typography.labelSmall,
                color = accent,
            )
        }
    }
}

@Composable
private fun categoryAccent(category: String): Color = when (category) {
    "文档", "PDF", "Word 文档" -> FileManagerColors.Blue
    "Excel 表格" -> FileManagerColors.Mint
    "PPT 演示", "压缩包" -> FileManagerColors.Orange
    "文本文档" -> FileManagerColors.Slate
    "图片" -> FileManagerColors.Purple
    "视频" -> FileManagerColors.Pink
    "音频" -> FileManagerColors.Cyan
    "安装包" -> FileManagerColors.Mint
    "代码文件" -> FileManagerColors.Purple
    else -> FileManagerColors.Slate
}
