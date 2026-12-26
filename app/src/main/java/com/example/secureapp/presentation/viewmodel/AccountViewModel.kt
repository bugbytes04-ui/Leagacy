package com.example.secureapp.presentation.viewmodel

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.secureapp.data.backup.BackupManager
import com.example.secureapp.data.repository.ChangeResult
import com.example.secureapp.data.repository.UserRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

class AccountViewModel(
    private val repository: UserRepository,
    currentUsername: String,
    private val backupManager: BackupManager? = null,
    private val appContext: Context? = null
) : ViewModel() {

    private val _message = MutableStateFlow<String?>(null)
    val message: StateFlow<String?> = _message

    /**
     * Mutable so that after a successful rename the next change() call queries
     * the NEW primary key — a stale captured value caused "User not found".
     */
    private var activeUsername: String = currentUsername

    val username: String get() = activeUsername

    fun change(
        currentPassword: String,
        newUsername: String,
        newPassword: String,
        confirmPassword: String,
        onChanged: (String?) -> Unit
    ) {
        _message.value = null
        when {
            currentPassword.isEmpty() -> {
                _message.value = "Enter your current password"
                return
            }
            newUsername.isBlank() -> {
                _message.value = "Username cannot be blank"
                return
            }
            newPassword.isEmpty() -> {
                _message.value = "New password cannot be blank"
                return
            }
            newPassword != confirmPassword -> {
                _message.value = "New passwords do not match"
                return
            }
        }
        viewModelScope.launch {
            when (val result = repository.changeCredentials(
                currentUsername = activeUsername,
                currentPassword = currentPassword,
                newUsername = newUsername,
                newPassword = newPassword
            )) {
                is ChangeResult.Success -> {
                    activeUsername = newUsername.trim()
                    _message.value = "Credentials updated"
                    onChanged(activeUsername)
                }
                is ChangeResult.WrongPassword ->
                    _message.value = "Current password is incorrect"
                is ChangeResult.UsernameTaken ->
                    _message.value = "That username is already in use"
                is ChangeResult.Invalid ->
                    _message.value = result.message
            }
        }
    }

    fun clearMessage() {
        _message.value = null
    }

    /** Writes a full JSON backup of every table to [uri]. */
    fun backup(uri: Uri) {
        val manager = backupManager
        val context = appContext
        if (manager == null || context == null) {
            _message.value = "Backup unavailable"
            return
        }
        viewModelScope.launch {
            _message.value = null
            try {
                manager.exportTo(context, uri)
                _message.value = "Backup saved"
            } catch (e: Exception) {
                _message.value = "Backup failed: ${e.message ?: "unknown error"}"
            }
        }
    }

    /**
     * Replaces all data with the JSON file at [uri]. Credentials are NOT
     * wiped — the local username/password keep working after a restore.
     */
    fun restore(uri: Uri) {
        val manager = backupManager
        val context = appContext
        if (manager == null || context == null) {
            _message.value = "Restore unavailable"
            return
        }
        viewModelScope.launch {
            _message.value = null
            try {
                manager.importFrom(context, uri)
                _message.value = "Restore complete"
            } catch (e: Exception) {
                _message.value = "Restore failed: ${e.message ?: "invalid file"}"
            }
        }
    }
}