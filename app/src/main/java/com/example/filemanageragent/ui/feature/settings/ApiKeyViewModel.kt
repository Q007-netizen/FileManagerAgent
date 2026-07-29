package com.example.filemanageragent.ui.feature.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import com.example.filemanageragent.data.security.SecureApiKeyStore
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

data class ApiKeyUiState(
    val input: String = "",
    val hasSavedKey: Boolean = false,
    val message: String? = null,
)

class ApiKeyViewModel(private val keyStore: SecureApiKeyStore) : ViewModel() {
    private val _uiState = MutableStateFlow(ApiKeyUiState(hasSavedKey = keyStore.hasKey()))
    val uiState: StateFlow<ApiKeyUiState> = _uiState.asStateFlow()

    fun updateInput(value: String) = _uiState.update { it.copy(input = value, message = null) }

    fun save() = runCatching { keyStore.save(uiState.value.input) }
        .onSuccess { _uiState.value = ApiKeyUiState(hasSavedKey = true, message = "API Key 已加密保存") }
        .onFailure { error -> _uiState.update { it.copy(message = error.message ?: "保存失败") } }

    fun clear() {
        keyStore.clear()
        _uiState.value = ApiKeyUiState(message = "已删除本机 API Key")
    }

    companion object {
        fun factory(keyStore: SecureApiKeyStore) = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T = ApiKeyViewModel(keyStore) as T
        }
    }
}

