package com.example.filemanageragent.ui.feature.auth

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.filemanageragent.data.repository.AuthRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class LoginUiState(
    val username: String = "",
    val password: String = "",
    val isLoading: Boolean = false,
    val isSuccess: Boolean = false,
    val message: String? = null,
)

class LoginViewModel(private val repository: AuthRepository) : ViewModel() {
    private val _uiState = MutableStateFlow(LoginUiState())
    val uiState: StateFlow<LoginUiState> = _uiState.asStateFlow()

    fun updateUsername(value: String) = _uiState.update { it.copy(username = value, message = null) }
    fun updatePassword(value: String) = _uiState.update { it.copy(password = value, message = null) }

    fun login() = viewModelScope.launch {
        val state = uiState.value
        if (state.username.isBlank() || state.password.isBlank()) {
            _uiState.update { it.copy(message = "请输入账号和密码") }
            return@launch
        }
        if (state.password.length < 6) {
            _uiState.update { it.copy(message = "密码至少需要 6 位") }
            return@launch
        }
        _uiState.update { it.copy(isLoading = true, message = null) }
        repository.login(state.username.trim(), state.password)
            .onSuccess { session ->
                _uiState.update {
                    it.copy(isLoading = false, isSuccess = true, message = "欢迎，${session.displayName}")
                }
            }
            .onFailure { error -> _uiState.update { it.copy(isLoading = false, message = error.message ?: "登录失败") } }
    }

    companion object {
        fun factory(repository: AuthRepository) = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T = LoginViewModel(repository) as T
        }
    }
}
