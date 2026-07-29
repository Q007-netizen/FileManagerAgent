package com.example.filemanageragent.ui.feature.files

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.filemanageragent.data.preferences.AppPreferencesStore
import com.example.filemanageragent.data.preferences.FileSortOrder
import com.example.filemanageragent.data.repository.CloudSyncOutboxWriter
import com.example.filemanageragent.data.repository.FileRepository
import com.example.filemanageragent.domain.model.IndexedFile
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.util.Locale

enum class FileCollectionMode { ALL, RECENT, FAVORITES }

data class FileCollectionUiState(
    val files: List<IndexedFile> = emptyList(),
    val fileSortOrder: FileSortOrder = FileSortOrder.MODIFIED_DESC,
    val isLoading: Boolean = true,
    val isWorking: Boolean = false,
    val message: String? = null,
)

class FileCollectionViewModel(
    private val repository: FileRepository,
    private val preferencesStore: AppPreferencesStore,
    private val cloudSyncOutboxWriter: CloudSyncOutboxWriter?,
    mode: FileCollectionMode,
) : ViewModel() {
    private val source = when (mode) {
        FileCollectionMode.ALL -> repository.observeAllFiles()
        FileCollectionMode.RECENT -> repository.observeRecentFiles(100)
        FileCollectionMode.FAVORITES -> repository.observeFavorites()
    }
    private val operation = MutableStateFlow(OperationState())

    val uiState: StateFlow<FileCollectionUiState> = combine(
        source,
        operation,
        preferencesStore.state,
    ) { files, currentOperation, preferences ->
        FileCollectionUiState(
            files = files.sortedUsing(preferences.fileSortOrder),
            fileSortOrder = preferences.fileSortOrder,
            isLoading = false,
            isWorking = currentOperation.isWorking,
            message = currentOperation.message,
        )
    }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), FileCollectionUiState())

    fun toggleFavorite(id: Long) = viewModelScope.launch { repository.toggleFavorite(id) }

    fun recordOpened(id: Long) = viewModelScope.launch { repository.recordFileOpened(id) }

    fun rename(fileId: Long, newName: String) = runFileOperation("重命名成功", "重命名失败") {
        repository.rename(fileId, newName).getOrThrow()
    }

    fun move(fileIds: Collection<Long>, targetTreeUri: String) = runBatchOperation(fileIds, "移动") {
        repository.move(it, targetTreeUri)
    }

    fun moveToTrash(fileIds: Collection<Long>) = runBatchOperation(fileIds, "移入回收站") {
        repository.moveToTrash(it)
    }

    fun setCustomCategoryMembership(
        categoryId: String,
        fileIds: Collection<Long>,
        assigned: Boolean,
    ) = viewModelScope.launch {
        preferencesStore.setFilesInCustomCategory(categoryId, fileIds, assigned)
            .onSuccess {
                cloudSyncOutboxWriter?.enqueueCategoryMembership(
                    categoryId = categoryId,
                    fileIds = fileIds,
                    assigned = assigned,
                )
                operation.value = OperationState(
                    message = if (assigned) "已添加到虚拟分类" else "已从虚拟分类移除",
                )
            }
            .onFailure { error ->
                operation.value = OperationState(message = error.message ?: "更新分类失败")
            }
    }

    fun clearMessage() {
        operation.value = operation.value.copy(message = null)
    }

    private fun runFileOperation(
        successMessage: String,
        failureMessage: String,
        block: suspend () -> Unit,
    ) = viewModelScope.launch {
        operation.value = OperationState(isWorking = true)
        runCatching { block() }
            .onSuccess { operation.value = OperationState(message = successMessage) }
            .onFailure { error -> operation.value = OperationState(message = error.message ?: failureMessage) }
    }

    private fun runBatchOperation(
        fileIds: Collection<Long>,
        actionLabel: String,
        action: suspend (Long) -> Result<Unit>,
    ) = viewModelScope.launch {
        if (fileIds.isEmpty()) return@launch
        operation.value = OperationState(isWorking = true)
        var succeeded = 0
        var firstError: Throwable? = null
        fileIds.forEach { id ->
            action(id)
                .onSuccess { succeeded++ }
                .onFailure { if (firstError == null) firstError = it }
        }
        val failed = fileIds.size - succeeded
        operation.value = OperationState(
            message = when {
                failed == 0 -> if (succeeded == 1) "${actionLabel}成功" else "已${actionLabel} $succeeded 个文件"
                succeeded == 0 -> firstError?.message ?: "${actionLabel}失败"
                else -> "已完成 $succeeded 个，失败 $failed 个"
            }
        )
    }

    private data class OperationState(
        val isWorking: Boolean = false,
        val message: String? = null,
    )

    companion object {
        fun factory(
            repository: FileRepository,
            preferencesStore: AppPreferencesStore,
            mode: FileCollectionMode,
            cloudSyncOutboxWriter: CloudSyncOutboxWriter? = null,
        ) = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T =
                FileCollectionViewModel(
                    repository,
                    preferencesStore,
                    cloudSyncOutboxWriter,
                    mode,
                ) as T
        }
    }
}

private fun List<IndexedFile>.sortedUsing(order: FileSortOrder): List<IndexedFile> = when (order) {
    FileSortOrder.MODIFIED_DESC -> sortedByDescending { it.modifiedAtMillis }
    FileSortOrder.NAME_ASC -> sortedBy { it.displayName.lowercase(Locale.ROOT) }
    FileSortOrder.SIZE_DESC -> sortedByDescending { it.sizeBytes }
}
