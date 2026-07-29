package com.example.filemanageragent.ui.feature.files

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

data class FileDetailUiState(
    val file: IndexedFile? = null,
    val isWorking: Boolean = false,
    val message: String? = null,
    val movedToTrash: Boolean = false,
)

class FileDetailViewModel(
    private val repository: FileRepository,
    private val fileId: Long,
) : ViewModel() {
    private data class Operation(val working: Boolean = false, val message: String? = null, val moved: Boolean = false)
    private val operation = MutableStateFlow(Operation())
    val uiState: StateFlow<FileDetailUiState> = combine(
        repository.observeFile(fileId),
        operation,
    ) { file, op -> FileDetailUiState(file, op.working, op.message, op.moved) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), FileDetailUiState())

    fun toggleFavorite() = viewModelScope.launch { repository.toggleFavorite(fileId) }

    fun recordOpened() = viewModelScope.launch { repository.recordFileOpened(fileId) }

    fun saveNote(note: String) = viewModelScope.launch {
        repository.updateNote(fileId, note)
        operation.value = Operation(message = "备注已保存")
    }

    fun rename(newName: String) = viewModelScope.launch {
        operation.value = Operation(working = true, message = "正在重命名…")
        repository.rename(fileId, newName)
            .onSuccess { operation.value = Operation(message = "重命名成功") }
            .onFailure { operation.value = Operation(message = it.message ?: "重命名失败") }
    }

    fun moveToTrash() = viewModelScope.launch {
        operation.value = Operation(working = true, message = "正在安全移入回收站…")
        repository.moveToTrash(fileId)
            .onSuccess { operation.value = Operation(message = "已移入回收站", moved = true) }
            .onFailure { operation.value = Operation(message = it.message ?: "移动失败") }
    }

    fun move(targetTreeUri: String) = viewModelScope.launch {
        operation.value = Operation(working = true, message = "正在移动…")
        repository.move(fileId, targetTreeUri)
            .onSuccess { operation.value = Operation(message = "移动成功") }
            .onFailure { operation.value = Operation(message = it.message ?: "移动失败") }
    }

    fun clearMessage() {
        operation.value = operation.value.copy(message = null)
    }

    companion object {
        fun factory(repository: FileRepository, fileId: Long) = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T = FileDetailViewModel(repository, fileId) as T
        }
    }
}
