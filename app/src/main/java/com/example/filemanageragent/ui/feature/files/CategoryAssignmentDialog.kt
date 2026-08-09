package com.example.filemanageragent.ui.feature.files

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Label
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.filemanageragent.data.preferences.CustomFileCategory
import com.example.filemanageragent.ui.theme.FileManagerColors

@Composable
internal fun CategoryAssignmentDialog(
    categories: List<CustomFileCategory>,
    selectedFileIds: Set<Long>,
    onMembershipChanged: (CustomFileCategory, Boolean) -> Unit,
    onDismiss: () -> Unit,
    membershipChangesEnabled: Boolean = true,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (selectedFileIds.size > 1) "管理 ${selectedFileIds.size} 个文件的分类" else "管理文件分类") },
        text = {
            Column {
                Text(
                    text = "勾选虚拟分类只会建立归属关系，不会移动原文件。",
                    color = FileManagerColors.TextBody,
                    modifier = Modifier.padding(bottom = 8.dp),
                )
                LazyColumn(modifier = Modifier.heightIn(max = 320.dp)) {
                    items(categories, key = { it.id }) { category ->
                        val allAssigned = selectedFileIds.isNotEmpty() && selectedFileIds.all { it in category.fileIds }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable(
                                    enabled = membershipChangesEnabled,
                                    onClickLabel = if (allAssigned) "从${category.name}移除" else "添加到${category.name}",
                                    onClick = { onMembershipChanged(category, !allAssigned) },
                                )
                                .padding(vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = FileManagerColors.CyanSoft,
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Outlined.Label,
                                    contentDescription = null,
                                    modifier = Modifier.padding(8.dp).size(20.dp),
                                    tint = FileManagerColors.Cyan,
                                )
                            }
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(horizontal = 11.dp),
                            ) {
                                Text(
                                    text = category.name,
                                    color = FileManagerColors.TextPrimary,
                                    fontWeight = FontWeight.Medium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = "${category.fileIds.size} 个文件",
                                    modifier = Modifier.padding(top = 2.dp),
                                    color = FileManagerColors.TextMuted,
                                )
                            }
                            Checkbox(
                                checked = allAssigned,
                                enabled = membershipChangesEnabled,
                                onCheckedChange = { onMembershipChanged(category, it) },
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("完成")
            }
        },
    )
}
