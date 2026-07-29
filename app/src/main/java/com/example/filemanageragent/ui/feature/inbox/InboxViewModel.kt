package com.example.filemanageragent.ui.feature.inbox

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.filemanageragent.data.repository.FileRepository
import com.example.filemanageragent.domain.model.IndexedFile
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class InboxUiState(
    val pendingFiles: List<IndexedFile> = emptyList(),
    val processedFiles: List<IndexedFile> = emptyList(),
    val isLoading: Boolean = true,
    val isWorking: Boolean = false,
    val message: String? = null,
)

private data class InboxOperation(
    val isWorking: Boolean = false,
    val message: String? = null,
)

class InboxViewModel(private val repository: FileRepository) : ViewModel() {
    private val operation = MutableStateFlow(InboxOperation())

    val uiState: StateFlow<InboxUiState> = combine(
        repository.observeInbox(),
        repository.observeProcessedFiles(),
        operation,
    ) { pendingFiles, processedFiles, currentOperation ->
        InboxUiState(
            pendingFiles = pendingFiles,
            processedFiles = processedFiles,
            isLoading = false,
            isWorking = currentOperation.isWorking,
            message = currentOperation.message,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), InboxUiState())

    fun toggleFavorite(id: Long) = viewModelScope.launch {
        repository.toggleFavorite(id)
    }

    fun recordOpened(id: Long) = viewModelScope.launch { repository.recordFileOpened(id) }

    fun markProcessed(id: Long) = markProcessed(listOf(id))

    fun markProcessed(ids: Collection<Long>) = viewModelScope.launch {
        if (ids.isEmpty()) return@launch
        operation.value = InboxOperation(isWorking = true)
        runCatching { ids.forEach { repository.markProcessed(it) } }
            .onSuccess {
                operation.value = InboxOperation(
                    message = if (ids.size == 1) "已标记为已处理" else "已整理 ${ids.size} 个文件",
                )
            }
            .onFailure {
                operation.value = InboxOperation(message = it.message ?: "整理文件失败")
            }
    }

    fun move(id: Long, targetTreeUri: String) = viewModelScope.launch {
        operation.value = InboxOperation(isWorking = true)
        repository.move(id, targetTreeUri)
            .onSuccess { operation.value = InboxOperation(message = "文件移动成功") }
            .onFailure { operation.value = InboxOperation(message = it.message ?: "移动文件失败") }
    }

    fun moveToTrash(id: Long) = viewModelScope.launch {
        operation.value = InboxOperation(isWorking = true)
        repository.moveToTrash(id)
            .onSuccess { operation.value = InboxOperation(message = "已移入回收站") }
            .onFailure { operation.value = InboxOperation(message = it.message ?: "移入回收站失败") }
    }

    fun clearMessage() {
        operation.value = operation.value.copy(message = null)
    }

    companion object {
        fun factory(repository: FileRepository) = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T = InboxViewModel(repository) as T
        }
    }
}
