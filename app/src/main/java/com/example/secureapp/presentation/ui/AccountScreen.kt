package com.example.secureapp.presentation.ui

import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.TextButton
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import com.example.secureapp.data.StoreProfile
import com.example.secureapp.domain.model.StoreDetails
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.example.secureapp.presentation.viewmodel.AccountViewModel
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Account settings: change username/password + full data backup & restore.
 * Requires the current password to authorise a credential change.
 */
@Composable
fun AccountScreen(
    viewModel: AccountViewModel,
    current: Screen,
    onNavigate: (Screen) -> Unit,
    onLogout: () -> Unit,
    onCredentialsChanged: (String?) -> Unit
) {
    val message by viewModel.message.collectAsState()

    val context = LocalContext.current
    var store by remember(context, message) { mutableStateOf(StoreProfile.load(context)) }
    var editingStore by rememberSaveable { mutableStateOf(false) }
    if (editingStore) {
        StoreDetailsDialog(store, onCancel = { editingStore = false }) { updated ->
            StoreProfile.save(context, updated)
            store = updated
            editingStore = false
            android.widget.Toast.makeText(context, "Billing details saved", android.widget.Toast.LENGTH_SHORT).show()
        }
    }

    var currentPassword by remember { mutableStateOf("") }
    var newUsername by remember { mutableStateOf(viewModel.username) }
    var newPassword by remember { mutableStateOf("") }
    var confirmPassword by remember { mutableStateOf("") }

    val successMessages = setOf("Credentials updated", "Backup saved", "Restore complete")

    val backupLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        uri?.let { viewModel.backup(it) }
    }

    val restoreLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        uri?.let { viewModel.restore(it) }
    }

    AppShell(current = current, onNavigate = onNavigate, onLogout = onLogout) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = "Settings",
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold
            )

            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    SectionTitle("Billing details")
                    Text(store.name, fontWeight = FontWeight.Bold)
                    listOf(store.address, store.phone, store.email).filter { it.isNotBlank() }.forEach {
                        Text(it, style = MaterialTheme.typography.bodyMedium)
                    }
                    if (store.gstin.isNotBlank()) Text("GSTIN: ${store.gstin}")
                    OutlinedButton(
                        onClick = { editingStore = true },
                        modifier = Modifier.fillMaxWidth()
                    ) { Text("Edit billing details") }
                }
            }

            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = "Backup & Restore",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = "Backup saves every sale, purchase, expense, invoice and stock " +
                            "record as one JSON file. Restore replaces all current data with the " +
                            "file's contents (keep a recent backup first).",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedButton(
                        onClick = {
                            val stamp = SimpleDateFormat("yyyyMMdd-HHmm", Locale.US).format(Date())
                            backupLauncher.launch("legacy-backup-$stamp.json")
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) { Text("Backup data to file") }
                    OutlinedButton(
                        onClick = { restoreLauncher.launch(arrayOf("*/*")) },
                        modifier = Modifier.fillMaxWidth()
                    ) { Text("Restore data from file") }
                }
            }

            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = "Change username & password",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = "Logged in as: ${viewModel.username}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    OutlinedTextField(
                        value = currentPassword,
                        onValueChange = { currentPassword = it },
                        label = { Text("Current password") },
                        visualTransformation = PasswordVisualTransformation(),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    OutlinedTextField(
                        value = newUsername,
                        onValueChange = { newUsername = it },
                        label = { Text("New username") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    OutlinedTextField(
                        value = newPassword,
                        onValueChange = { newPassword = it },
                        label = { Text("New password") },
                        visualTransformation = PasswordVisualTransformation(),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    OutlinedTextField(
                        value = confirmPassword,
                        onValueChange = { confirmPassword = it },
                        label = { Text("Confirm new password") },
                        visualTransformation = PasswordVisualTransformation(),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    PrimaryButton("Save Changes") {
                        viewModel.change(
                            currentPassword,
                            newUsername,
                            newPassword,
                            confirmPassword,
                            onCredentialsChanged
                        )
                    }

                    message?.let {
                        Text(
                            text = it,
                            style = MaterialTheme.typography.bodyMedium,
                            color = if (it in successMessages) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.error
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun StoreDetailsDialog(store: StoreDetails, onCancel: () -> Unit, onSave: (StoreDetails) -> Unit) {
    var name by rememberSaveable { mutableStateOf(store.name) }
    var address by rememberSaveable { mutableStateOf(store.address) }
    var phone by rememberSaveable { mutableStateOf(store.phone) }
    var email by rememberSaveable { mutableStateOf(store.email) }
    var gstin by rememberSaveable { mutableStateOf(store.gstin) }
    val validPhone = phone.isBlank() || (phone.count { it.isDigit() } in 7..15 &&
        phone.all { it.isDigit() || it in " +()-" })
    val validEmail = email.isBlank() || android.util.Patterns.EMAIL_ADDRESS.matcher(email.trim()).matches()
    val validGstin = gstin.isBlank() || Regex("[A-Z0-9]{15}").matches(gstin.trim())
    AlertDialog(
        onDismissRequest = onCancel,
        title = { Text("Store billing details") },
        text = {
            Column(
                Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text("These details appear on new bills until you change them.", style = MaterialTheme.typography.bodySmall)
                LabeledField("Store name (required)", name, { name = it })
                OutlinedTextField(
                    value = address, onValueChange = { address = it },
                    label = { Text("Store address") }, modifier = Modifier.fillMaxWidth(),
                    minLines = 2, maxLines = 4
                )
                LabeledField("Phone number", phone, { phone = it }, keyboardType = KeyboardType.Phone)
                if (!validPhone) Text("Enter 7 to 15 digits.", color = MaterialTheme.colorScheme.error)
                LabeledField("Email", email, { email = it }, keyboardType = KeyboardType.Email)
                if (!validEmail) Text("Enter a valid email address.", color = MaterialTheme.colorScheme.error)
                LabeledField("GSTIN (optional)", gstin, { gstin = it.uppercase() })
                if (!validGstin) Text("Enter 15 letters or digits.", color = MaterialTheme.colorScheme.error)
            }
        },
        confirmButton = {
            Button(
                enabled = name.isNotBlank() && validPhone && validEmail && validGstin,
                onClick = { onSave(StoreDetails(name.trim(), address.trim(), phone.trim(), email.trim(), gstin.trim())) }
            ) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onCancel) { Text("Cancel") } }
    )
}
