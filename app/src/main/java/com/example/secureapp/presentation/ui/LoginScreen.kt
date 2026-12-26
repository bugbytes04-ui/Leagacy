package com.example.secureapp.presentation.ui

import androidx.compose.foundation.layout.heightIn
import android.content.Context
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.secureapp.presentation.viewmodel.LoginViewModel
import com.example.secureapp.utils.BiometricAuth

@Composable
fun LoginScreen(viewModel: LoginViewModel, onLoggedIn: (String) -> Unit) {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("legacy_login", Context.MODE_PRIVATE) }
    val state by viewModel.state.collectAsState()
    var username by rememberSaveable { mutableStateOf(prefs.getString("username", "").orEmpty()) }
    var password by remember { mutableStateOf("") }
    var visible by remember { mutableStateOf(false) }
    val biometricAvailable = remember(context) { BiometricAuth.canAuthenticate(context) }
    var useBiometrics by rememberSaveable { mutableStateOf(false) }

    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text("LEGACY", style = MaterialTheme.typography.headlineLarge, letterSpacing = 5.sp)
        Text("Wear Your Legacy", color = LegacyColors.Terracotta)
        Card(colors = CardDefaults.cardColors(containerColor = LegacyColors.Card)) {
            Column(Modifier.widthIn(max = 460.dp).padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("Admin Sign In", style = MaterialTheme.typography.titleLarge)
                OutlinedTextField(
                    value = username,
                    onValueChange = { username = it },
                    label = { Text("Username") },
                    singleLine = true,
                    enabled = !state.loading,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = password,
                    onValueChange = { password = it },
                    label = { Text("Password") },
                    singleLine = true,
                    enabled = !state.loading,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    visualTransformation = if (visible) VisualTransformation.None else PasswordVisualTransformation(),
                    trailingIcon = {
                        TextButton(onClick = { visible = !visible }) {
                            Text(if (visible) "Hide" else "Show")
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Fingerprint, contentDescription = null)
                    Text("Use fingerprint or biometric unlock next time", Modifier.weight(1f).padding(horizontal = 8.dp))
                    Switch(
                        checked = useBiometrics && biometricAvailable,
                        onCheckedChange = { useBiometrics = it },
                        enabled = biometricAvailable && !state.loading
                    )
                }
                if (!biometricAvailable) {
                    Text("Biometric unlock unavailable. Check fingerprint setup in Android settings.",
                        style = MaterialTheme.typography.bodySmall)
                }
                state.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                Button(
                    enabled = !state.loading,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 50.dp),
                    onClick = {
                        val name = username.trim()
                        viewModel.login(name, password) { success ->
                            password = ""
                            if (success) {
                                val editor = prefs.edit().remove("session_active")
                                if (useBiometrics) {
                                    editor.putString("username", name)
                                    if (BiometricAuth.canAuthenticate(context)) {
                                        editor.putBoolean("session_active", true)
                                    }
                                } else {
                                    editor.remove("username")
                                }
                                editor.apply()
                                onLoggedIn(name)
                            }
                        }
                    }
                ) {
                    Text(if (state.loading) "Signing in..." else "Sign In")
                }
            }
        }
    }
}

