package com.example.secureapp.data.repository

import com.example.secureapp.data.dao.UserDao
import com.example.secureapp.data.entity.User
import com.example.secureapp.utils.EncryptionUtil

/** Outcome of a credential-change request, so the UI can show a precise message. */
sealed class ChangeResult {
    data object Success : ChangeResult()
    data object WrongPassword : ChangeResult()
    data object UsernameTaken : ChangeResult()
    data class Invalid(val message: String) : ChangeResult()
}

class UserRepository(private val dao: UserDao) {

    /**
     * Creates the initial demo account only when the users table is completely
     * empty (first launch). Seeding whenever "admin" is missing would recreate
     * admin/admin123 after a rename — a known backdoor.
     */
    suspend fun ensureDefaultUser() {
        if (dao.count() == 0) {
            dao.insert(User("admin", EncryptionUtil.encrypt("admin123")))
        }
    }

    suspend fun login(username: String, password: String): Boolean {
        val user = dao.findByUsername(username) ?: return false
        return try {
            EncryptionUtil.decrypt(user.passwordEncrypted) == password
        } catch (e: Exception) {
            false
        }
    }

    /**
     * Changes the logged-in user's credentials. Verifies the current password,
     * optionally renames the username (rejecting a name that's already taken),
     * and sets a new password. Returns [ChangeResult] so the caller can report
     * exactly what went wrong.
     */
    suspend fun changeCredentials(
        currentUsername: String,
        currentPassword: String,
        newUsername: String,
        newPassword: String
    ): ChangeResult {
        val current = dao.findByUsername(currentUsername) ?: return ChangeResult.Invalid("User not found")
        val authOk = try {
            EncryptionUtil.decrypt(current.passwordEncrypted) == currentPassword
        } catch (e: Exception) {
            false
        }
        if (!authOk) return ChangeResult.WrongPassword

        val targetName = newUsername.trim()
        if (targetName.isEmpty()) return ChangeResult.Invalid("Username cannot be blank")
        if (newPassword.isEmpty()) return ChangeResult.Invalid("Password cannot be blank")

        val target = dao.findByUsername(targetName)
        if (target != null && targetName != currentUsername) {
            return ChangeResult.UsernameTaken
        }

        // Rename is a PK change on the users table. Insert the new row FIRST so a
        // crash mid-update can never leave the users table empty (no lockout).
        if (targetName != currentUsername) {
            dao.insert(User(targetName, EncryptionUtil.encrypt(newPassword)))
            dao.deleteByUsername(currentUsername)
        } else {
            dao.insert(User(targetName, EncryptionUtil.encrypt(newPassword)))
        }
        return ChangeResult.Success
    }
}