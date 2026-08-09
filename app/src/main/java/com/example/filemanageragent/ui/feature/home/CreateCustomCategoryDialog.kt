package com.example.filemanageragent.ui.feature.home

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Label
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.example.filemanageragent.ui.theme.FileManagerColors

@Composable
internal fun CreateCustomCategoryDialog(
    name: String,
    onNameChange: (String) -> Unit,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            Icon(
                imageVector = Icons.AutoMirrored.Outlined.Label,
                contentDescription = null,
                tint = FileManagerColors.Blue,
            )
        },
        title = { Text("新建虚拟分类") },
        text = {
            Column {
                Text(
                    text = "虚拟分类只建立文件归属关系，不会移动、复制或修改手机中的原文件。",
                    color = FileManagerColors.TextBody,
                )
                OutlinedTextField(
                    value = name,
                    onValueChange = { if (it.length <= 20) onNameChange(it) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 16.dp),
                    label = { Text("分类名称") },
                    placeholder = { Text("例如：学习资料") },
                    supportingText = { Text("最多 20 个字符") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = onConfirm,
                enabled = name.isNotBlank(),
            ) {
                Text("创建分类")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("取消")
            }
        },
    )
}
