package com.example.filemanageragent.ui.feature.trash

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.filemanageragent.data.preferences.AppPreferencesStore
import com.example.filemanageragent.data.preferences.TrashRetentionPeriod
import com.example.filemanageragent.data.repository.FileRepository
import com.example.filemanageragent.domain.model.TrashItem
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class TrashUiState(
    val items: List<TrashItem> = emptyList(),
    val retentionPeriod: TrashRetentionPeriod = TrashRetentionPeriod.DAYS_30,
    val isWorking: Boolean = false,
    val message: String? = null,
)

private data class TrashOperation(
    val isWorking: Boolean = false,
    val message: String? = null,
)

class TrashViewModel(
    private val repository: FileRepository,
    private val preferencesStore: AppPreferencesStore,
) : ViewModel() {
    private val operation = MutableStateFlow(TrashOperation())

    val uiState: StateFlow<TrashUiState> = combine(
        repository.observeTrash(),
        operation,
        preferencesStore.state,
    ) { items, currentOperation, preferences ->
        TrashUiState(
            items = items,
            retentionPeriod = preferences.trashRetentionPeriod,
            isWorking = currentOperation.isWorking,
            message = currentOperation.message,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), TrashUiState())

    fun restore(id: Long) = restore(listOf(id))

    fun restore(ids: Collection<Long>) = viewModelScope.launch {
        if (ids.isEmpty()) return@launch
        operation.value = TrashOperation(isWorking = true)
        var succeeded = 0
        var failure: Throwable? = null
        for (id in ids) {
            val result = repository.restoreFromTrash(id)
            result.onSuccess { succeeded++ }.onFailure { if (failure == null) failure = it }
        }
        operation.value = TrashOperation(message = batchMessage("恢复", succeeded, ids.size, failure))
    }

    fun permanentlyDelete(id: Long) = permanentlyDelete(listOf(id))

    fun permanentlyDelete(ids: Collection<Long>) = viewModelScope.launch {
        if (ids.isEmpty()) return@launch
        operation.value = TrashOperation(isWorking = true)
        var succeeded = 0
        var failure: Throwable? = null
        for (id in ids) {
            val result = repository.permanentlyDelete(id)
            result.onSuccess { succeeded++ }.onFailure { if (failure == null) failure = it }
        }
        operation.value = TrashOperation(message = batchMessage("永久删除", succeeded, ids.size, failure))
    }

    fun purgeExpired() = viewModelScope.launch {
        operation.value = TrashOperation(isWorking = true)
        repository.purgeExpiredTrash()
            .onSuccess { count -> operation.value = TrashOperation(message = "已清理 $count 个到期文件") }
            .onFailure { operation.value = TrashOperation(message = it.message ?: "清理失败") }
    }

    fun setRetentionPeriod(value: TrashRetentionPeriod) {
        preferencesStore.setTrashRetentionPeriod(value)
        operation.value = TrashOperation(message = "之后移入的文件将${value.retentionActionText()}")
    }

    fun clearMessage() {
        operation.value = operation.value.copy(message = null)
    }

    private fun batchMessage(action: String, succeeded: Int, total: Int, error: Throwable?): String {
        val failed = total - succeeded
        return when {
            failed == 0 -> if (total == 1) "${action}成功" else "已${action} $total 个文件"
            succeeded == 0 -> error?.message ?: "${action}失败"
            else -> "已完成 $succeeded 个，失败 $failed 个"
        }
    }

    companion object {
        fun factory(
            repository: FileRepository,
            preferencesStore: AppPreferencesStore,
        ) = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T =
                TrashViewModel(repository, preferencesStore) as T
        }
    }
}

private fun TrashRetentionPeriod.retentionActionText(): String = if (isPermanent) {
    "永久保留"
} else {
    "保留 $label"
}
