package com.example.filemanageragent.ui.feature.agent

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.example.filemanageragent.data.remote.ConversationDto

@Composable
internal fun RenameConversationDialog(
    conversation: ConversationDto,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit,
) {
    var value by rememberSaveable(conversation.id) {
        mutableStateOf(conversation.title.orEmpty())
    }
    val normalizedTitle = value.trim()
    val isValid = normalizedTitle.isNotEmpty() && normalizedTitle.length <= 200
    val hasChanged = normalizedTitle != conversation.title?.trim().orEmpty()

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("修改会话标题") },
        text = {
            Column {
                OutlinedTextField(
                    value = value,
                    onValueChange = { input -> value = input.take(200) },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("会话标题") },
                    singleLine = true,
                    isError = value.isNotEmpty() && normalizedTitle.isEmpty(),
                    supportingText = {
                        Text(
                            text = "${value.length}/200",
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    },
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onConfirm(normalizedTitle) },
                enabled = isValid && hasChanged,
            ) {
                Text("保存")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("取消")
            }
        },
    )
}

@Composable
internal fun DeleteConversationDialog(
    conversation: ConversationDto,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("删除会话？") },
        text = {
            Text(
                "删除“${conversation.displayTitle()}”后，该会话将从历史记录中移除，当前无法在 App 内恢复。",
            )
        },
        confirmButton = {
            TextButton(onClick = onConfirm) {
                Text(
                    text = "删除",
                    color = MaterialTheme.colorScheme.error,
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("取消")
            }
        },
    )
}
