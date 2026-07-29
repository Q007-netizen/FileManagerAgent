package com.example.filemanageragent.ui.feature.agent

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.example.filemanageragent.data.remote.ConversationDto

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ConversationHistorySheet(
    conversations: List<ConversationDto>,
    currentConversationId: String?,
    isLoading: Boolean,
    actionConversationId: String?,
    error: String?,
    onDismiss: () -> Unit,
    onRefresh: () -> Unit,
    onNewConversation: () -> Unit,
    onSelect: (ConversationDto) -> Unit,
    onRename: (ConversationDto, String) -> Unit,
    onDelete: (ConversationDto) -> Unit,
) {
    var conversationToRename by remember { mutableStateOf<ConversationDto?>(null) }
    var conversationToDelete by remember { mutableStateOf<ConversationDto?>(null) }
    val isBusy = isLoading || actionConversationId != null

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 560.dp)
                .padding(horizontal = 18.dp),
        ) {
            HistorySheetHeader(
                isLoading = isBusy,
                onRefresh = onRefresh,
                onNewConversation = onNewConversation,
            )
            when {
                isBusy && conversations.isEmpty() -> HistoryLoadingState()
                error != null && conversations.isEmpty() -> HistoryErrorState(error, onRefresh)
                conversations.isEmpty() -> HistoryEmptyState(onNewConversation)
                else -> LazyColumn(
                    modifier = Modifier.fillMaxWidth(),
                    contentPadding = PaddingValues(top = 14.dp, bottom = 28.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    error?.let { message ->
                        item(key = "history-warning") {
                            Text(
                                message,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error,
                                modifier = Modifier.padding(
                                    start = 4.dp,
                                    end = 4.dp,
                                    bottom = 4.dp,
                                ),
                            )
                        }
                    }
                    items(conversations, key = { it.id }) { conversation ->
                        ConversationHistoryItem(
                            conversation = conversation,
                            selected = conversation.id == currentConversationId,
                            enabled = !isBusy,
                            actionInProgress = conversation.id == actionConversationId,
                            onClick = { onSelect(conversation) },
                            onRename = { conversationToRename = conversation },
                            onDelete = { conversationToDelete = conversation },
                        )
                    }
                }
            }
        }
    }
    conversationToRename?.let { conversation ->
        RenameConversationDialog(
            conversation = conversation,
            onDismiss = { conversationToRename = null },
            onConfirm = { title ->
                conversationToRename = null
                onRename(conversation, title)
            },
        )
    }
    conversationToDelete?.let { conversation ->
        DeleteConversationDialog(
            conversation = conversation,
            onDismiss = { conversationToDelete = null },
            onConfirm = {
                conversationToDelete = null
                onDelete(conversation)
            },
        )
    }
}

@Composable
private fun HistorySheetHeader(
    isLoading: Boolean,
    onRefresh: () -> Unit,
    onNewConversation: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Column {
            Text("历史会话", style = MaterialTheme.typography.titleLarge)
            Text(
                "继续之前的文件整理和问答",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Row {
            IconButton(onClick = onRefresh, enabled = !isLoading) {
                Icon(Icons.Outlined.Refresh, contentDescription = "刷新历史会话")
            }
            IconButton(onClick = onNewConversation, enabled = !isLoading) {
                Icon(Icons.Outlined.Add, contentDescription = "新建会话")
            }
        }
    }
}

@Composable
private fun HistoryLoadingState() {
    Column(
        modifier = Modifier.fillMaxWidth().padding(vertical = 40.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        CircularProgressIndicator(modifier = Modifier.size(28.dp), strokeWidth = 2.5.dp)
        Text(
            "正在读取会话…",
            modifier = Modifier.padding(top = 12.dp),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun HistoryErrorState(error: String, onRefresh: () -> Unit) {
    Column(
        modifier = Modifier.fillMaxWidth().padding(vertical = 30.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(error, color = MaterialTheme.colorScheme.onSurfaceVariant)
        TextButton(onClick = onRefresh) { Text("重新加载") }
    }
}

@Composable
private fun HistoryEmptyState(onNewConversation: () -> Unit) {
    Column(
        modifier = Modifier.fillMaxWidth().padding(vertical = 34.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text("还没有历史会话", style = MaterialTheme.typography.titleMedium)
        Text(
            "发送第一条消息后，会话会保存在这里。",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 6.dp),
        )
        Button(onClick = onNewConversation, modifier = Modifier.padding(top = 16.dp)) {
            Icon(Icons.Outlined.Add, contentDescription = null, modifier = Modifier.size(18.dp))
            Text("新建会话", modifier = Modifier.padding(start = 6.dp))
        }
    }
}
