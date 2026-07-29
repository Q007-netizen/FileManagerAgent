package com.example.filemanageragent.ui.feature.cleanup

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.filemanageragent.data.repository.FileRepository
import com.example.filemanageragent.domain.model.DuplicateGroup
import com.example.filemanageragent.domain.model.IndexedFile
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class CleanupUiState(
    val largeFiles: List<IndexedFile> = emptyList(),
    val duplicates: List<DuplicateGroup> = emptyList(),
    val isDetectingDuplicates: Boolean = false,
    val hasDetectedDuplicates: Boolean = false,
    val duplicateDetectionFailed: Boolean = false,
    val message: String? = null,
)

class CleanupViewModel(private val repository: FileRepository) : ViewModel() {
    private data class DuplicateState(
        val groups: List<DuplicateGroup> = emptyList(),
        val loading: Boolean = false,
        val detected: Boolean = false,
        val failed: Boolean = false,
        val message: String? = null,
    )
    private val duplicateState = MutableStateFlow(DuplicateState())
    val uiState: StateFlow<CleanupUiState> = combine(repository.observeLargeFiles(), duplicateState) { large, duplicate ->
        CleanupUiState(
            largeFiles = large,
            duplicates = duplicate.groups,
            isDetectingDuplicates = duplicate.loading,
            hasDetectedDuplicates = duplicate.detected,
            duplicateDetectionFailed = duplicate.failed,
            message = duplicate.message,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), CleanupUiState())

    fun detectDuplicates() = viewModelScope.launch {
        duplicateState.value = DuplicateState(loading = true, message = "正在计算 SHA-256，请保持应用在前台")
        repository.detectDuplicates()
            .onSuccess { groups -> duplicateState.value = DuplicateState(groups, detected = true, message = "检测完成") }
            .onFailure { error -> duplicateState.value = DuplicateState(failed = true, message = error.message ?: "检测失败") }
    }

    fun toggleFavorite(id: Long) = viewModelScope.launch { repository.toggleFavorite(id) }

    fun recordOpened(id: Long) = viewModelScope.launch { repository.recordFileOpened(id) }

    companion object {
        fun factory(repository: FileRepository) = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T = CleanupViewModel(repository) as T
        }
    }
}
