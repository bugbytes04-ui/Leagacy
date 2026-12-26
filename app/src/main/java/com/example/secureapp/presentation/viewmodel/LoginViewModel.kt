package com.example.secureapp.presentation.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.secureapp.data.repository.UserRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

class LoginViewModel(private val repository: UserRepository) : ViewModel() {

    data class UiState(
        val loading: Boolean = false,
        val error: String? = null
    )

    private val _state = MutableStateFlow(UiState())
    val state: StateFlow<UiState> = _state

    init {
        viewModelScope.launch {
            runCatching { repository.ensureDefaultUser() }
        }
    }

    fun login(username: String, password: String, onResult: (Boolean) -> Unit) {
        if (username.isBlank() || password.isBlank()) {
            _state.value = UiState(error = "Enter username and password")
            onResult(false)
            return
        }
        _state.value = UiState(loading = true)
        viewModelScope.launch {
            val success = repository.login(username.trim(), password)
            if (success) {
                _state.value = UiState()
                onResult(true)
            } else {
                _state.value = UiState(error = "Invalid username or password")
                onResult(false)
            }
        }
    }
}
