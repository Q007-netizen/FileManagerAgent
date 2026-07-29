package com.example.filemanageragent.ui.feature.home

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable

@Composable
internal fun DeleteCustomCategoryDialog(
    category: HomeCustomCategory,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
) {
    val hasFiles = category.fileCount > 0
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            Icon(
                imageVector = Icons.Outlined.DeleteOutline,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.error,
            )
        },
        title = { Text("删除“${category.name}”？") },
        text = {
            Text(
                if (hasFiles) {
                    "该分类中有 ${category.fileCount} 个文件。删除后只会清除这些文件与分类的关联，手机中的原文件不会被删除。此操作无法撤销。"
                } else {
                    "该分类当前没有文件。删除分类后无法撤销。"
                },
            )
        },
        confirmButton = {
            TextButton(onClick = onConfirm) {
                Text("删除分类", color = MaterialTheme.colorScheme.error)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("取消")
            }
        },
    )
}
