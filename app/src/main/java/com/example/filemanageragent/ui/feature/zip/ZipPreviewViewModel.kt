package com.example.filemanageragent.ui.feature.zip

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.filemanageragent.data.repository.FileRepository
import com.example.filemanageragent.domain.model.ZipPreview
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class ZipPreviewUiState(
    val preview: ZipPreview? = null,
    val isLoading: Boolean = true,
    val error: String? = null,
)

class ZipPreviewViewModel(
    private val repository: FileRepository,
    private val fileId: Long,
) : ViewModel() {
    private val _uiState = MutableStateFlow(ZipPreviewUiState())
    val uiState: StateFlow<ZipPreviewUiState> = _uiState.asStateFlow()

    init {
        loadPreview()
    }

    fun retry() = loadPreview()

    private fun loadPreview() {
        viewModelScope.launch {
            _uiState.value = ZipPreviewUiState(isLoading = true)
            repository.previewZip(fileId)
                .onSuccess { preview -> _uiState.value = ZipPreviewUiState(preview = preview, isLoading = false) }
                .onFailure { error -> _uiState.value = ZipPreviewUiState(isLoading = false, error = error.message ?: "预览失败") }
        }
    }

    companion object {
        fun factory(repository: FileRepository, fileId: Long) = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T = ZipPreviewViewModel(repository, fileId) as T
        }
    }
}
