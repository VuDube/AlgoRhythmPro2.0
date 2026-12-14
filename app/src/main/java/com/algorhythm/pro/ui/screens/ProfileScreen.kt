package com.algorhythm.pro.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Key
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.algorhythm.pro.BuildConfig
import com.algorhythm.pro.R
import com.algorhythm.pro.telegram.SyncState
import com.algorhythm.pro.telegram.TelegramSyncEngine
import com.algorhythm.pro.ui.AlgoViewModel
import java.text.DateFormat
import java.util.Date

@Composable
fun ProfileScreen(viewModel: AlgoViewModel) {
    val activeProfile by viewModel.activeProfile.collectAsStateWithLifecycle()

    val config by viewModel.configSnapshot.collectAsStateWithLifecycle()
    val syncState by viewModel.syncState.collectAsStateWithLifecycle()
    val autoListen by viewModel.autoListenEnabled.collectAsStateWithLifecycle()
    val exportMessageRes by viewModel.exportMessage.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var showClearDialog by remember { mutableStateOf(false) }
    var showBackupKeyDialog by remember { mutableStateOf(false) }
    var showRestoreKeyDialog by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Text(
            text = stringResource(R.string.tab_profile),
            style = MaterialTheme.typography.headlineSmall
        )

        SectionCard(title = stringResource(R.string.profiles_title)) {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(viewModel.profiles) { profile ->
                    FilterChip(
                        selected = profile.id == activeProfile.id,
                        onClick = { viewModel.switchProfile(profile.id) },
                        label = { Text(profile.name) }
                    )
                }
            }
            Text(
                text = activeProfile.description,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = stringResource(R.string.profiles_private_hint),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        SectionCard(title = stringResource(R.string.connections_title)) {
            Text(
                text = stringResource(R.string.connections_hint),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            ConnectionStatus(
                label = stringResource(R.string.connection_recognition),
                configured = config.acoustidConfigured
            )
            ConnectionStatus(
                label = stringResource(R.string.connection_insights),
                configured = config.geminiConfigured
            )
            ConnectionStatus(
                label = stringResource(R.string.connection_backup),
                configured = config.telegramConfigured
            )
            ConnectBackupSection(viewModel = viewModel, bound = config.telegramConfigured)
        }

        SectionCard(title = stringResource(R.string.security_title)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.security_lock_title),
                        style = MaterialTheme.typography.titleMedium
                    )
                    Text(
                        text = stringResource(R.string.security_lock_hint),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(
                    checked = config.vaultLockEnabled,
                    onCheckedChange = { viewModel.setVaultLock(it) }
                )
            }
        }

        SectionCard(title = stringResource(R.string.auto_listen_title)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.auto_listen_toggle_title),
                        style = MaterialTheme.typography.titleMedium
                    )
                    Text(
                        text = stringResource(R.string.auto_listen_hint),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(
                    checked = autoListen,
                    onCheckedChange = { viewModel.setAutoListen(it) }
                )
            }
            val exportLauncher = rememberLauncherForActivityResult(
                ActivityResultContracts.CreateDocument("application/jsonl")
            ) { uri ->
                if (uri != null) {
                    viewModel.exportListeningData(uri)
                }
            }
            TextButton(onClick = {
                exportLauncher.launch("algorhythm-listening-data.jsonl")
            }) {
                Text(stringResource(R.string.export_action))
            }
            exportMessageRes?.let { resId ->
                Text(
                    text = stringResource(resId),
                    style = MaterialTheme.typography.bodySmall,
                    color = if (resId == R.string.export_error) {
                        MaterialTheme.colorScheme.error
                    } else {
                        MaterialTheme.colorScheme.secondary
                    }
                )
            }
        }

        SectionCard(title = stringResource(R.string.backup_title)) {
            Text(
                text = stringResource(R.string.backup_hint),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            val lastBackup = TelegramSyncEngine.lastBackupTime(context)
            if (lastBackup > 0L) {
                Text(
                    text = stringResource(
                        R.string.backup_last_time,
                        DateFormat.getDateInstance(DateFormat.MEDIUM).format(Date(lastBackup))
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            val statusText = when (val state = syncState) {
                is SyncState.Working -> state.message
                is SyncState.Success -> state.message
                is SyncState.Failed -> state.message
                SyncState.Idle -> null
            }
            if (statusText != null) {
                Text(
                    text = statusText,
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (syncState is SyncState.Failed) {
                        MaterialTheme.colorScheme.error
                    } else {
                        MaterialTheme.colorScheme.secondary
                    }
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Button(onClick = { showBackupKeyDialog = true }) {
                    Text(stringResource(R.string.backup_action))
                }
                OutlinedButton(onClick = { showRestoreKeyDialog = true }) {
                    Text(stringResource(R.string.restore_action))
                }
            }
        }

        SectionCard(title = stringResource(R.string.danger_title)) {
            Text(
                text = stringResource(R.string.danger_clear_hint),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            OutlinedButton(onClick = { showClearDialog = true }) {
                Text(
                    text = stringResource(R.string.danger_clear_action),
                    color = MaterialTheme.colorScheme.error
                )
            }
        }

        SectionCard(title = stringResource(R.string.about_title)) {
            Text(
                text = stringResource(R.string.about_version, BuildConfig.VERSION_NAME),
                style = MaterialTheme.typography.bodyMedium
            )
            Text(
                text = stringResource(R.string.about_attribution),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Spacer(modifier = Modifier.height(8.dp))
    }

    if (showBackupKeyDialog) {
        BackupKeyDialog(
            title = stringResource(R.string.backup_key_dialog_title),
            hint = stringResource(R.string.backup_key_dialog_hint),
            confirmLabel = stringResource(R.string.backup_action)
        ) { passphrase, rememberKey ->
            showBackupKeyDialog = false
            viewModel.backupNow(passphrase?.toCharArray(), rememberKey)
        }
    }

    if (showRestoreKeyDialog) {
        BackupKeyDialog(
            title = stringResource(R.string.backup_key_dialog_title),
            hint = stringResource(R.string.backup_key_restore_hint),
            confirmLabel = stringResource(R.string.restore_action)
        ) { passphrase, _ ->
            showRestoreKeyDialog = false
            viewModel.restoreBackup(passphrase?.toCharArray())
        }
    }

    if (showClearDialog) {
        AlertDialog(
            onDismissRequest = { showClearDialog = false },
            title = { Text(stringResource(R.string.danger_clear_confirm_title)) },
            text = { Text(stringResource(R.string.danger_clear_confirm_text)) },
            confirmButton = {
                TextButton(onClick = {
                    showClearDialog = false
                    viewModel.clearLibrary()
                }) {
                    Text(
                        text = stringResource(R.string.danger_clear_action),
                        color = MaterialTheme.colorScheme.error
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearDialog = false }) {
                    Text(stringResource(R.string.action_cancel))
                }
            }
        )
    }
}

@Composable
private fun SectionCard(title: String, content: @Composable () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Filled.Key,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
                Spacer(modifier = Modifier.padding(start = 8.dp))
                Text(text = title, style = MaterialTheme.typography.titleMedium)
            }
            content()
        }
    }
}

@Composable
private fun ConnectionStatus(label: String, configured: Boolean) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.weight(1f)
        )
        Text(
            text = stringResource(
                if (configured) R.string.connection_state_on else R.string.connection_state_off
            ),
            style = MaterialTheme.typography.labelMedium,
            color = if (configured) {
                MaterialTheme.colorScheme.secondary
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant
            }
        )
    }
}

@Composable
private fun ConnectBackupSection(viewModel: AlgoViewModel, bound: Boolean) {
    val bindingState by viewModel.bindingState.collectAsStateWithLifecycle()
    when (bindingState) {
        is com.algorhythm.pro.ui.BindingState.Working -> {
            val code = (bindingState as com.algorhythm.pro.ui.BindingState.Working).code
            Text(
                text = stringResource(R.string.binding_code_hint, code),
                style = MaterialTheme.typography.bodyMedium
            )
            Text(
                text = stringResource(R.string.binding_waiting),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            TextButton(onClick = { viewModel.resetBinding() }) {
                Text(stringResource(R.string.action_cancel))
            }
        }
        com.algorhythm.pro.ui.BindingState.Connected -> Text(
            text = stringResource(R.string.binding_connected),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.secondary
        )
        com.algorhythm.pro.ui.BindingState.Failed -> {
            Text(
                text = stringResource(R.string.binding_failed),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error
            )
            TextButton(onClick = { viewModel.resetBinding() }) {
                Text(stringResource(R.string.action_cancel))
            }
        }
        com.algorhythm.pro.ui.BindingState.Idle -> {
            if (!bound) {
                Button(onClick = { viewModel.startChatBinding() }) {
                    Text(stringResource(R.string.binding_connect_action))
                }
            }
        }
    }
}

@Composable
private fun BackupKeyDialog(
    title: String,
    hint: String,
    confirmLabel: String,
    onConfirm: (String?, Boolean) -> Unit
) {
    var passphrase by remember { mutableStateOf("") }
    var rememberKey by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = { onConfirm(null, false) },
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = hint,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = passphrase,
                    onValueChange = { passphrase = it },
                    modifier = Modifier.fillMaxWidth(),
                    visualTransformation = PasswordVisualTransformation(),
                    singleLine = true
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Switch(checked = rememberKey, onCheckedChange = { rememberKey = it })
                    Spacer(modifier = Modifier.padding(start = 8.dp))
                    Text(
                        text = stringResource(R.string.backup_key_remember),
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onConfirm(passphrase.takeIf { it.isNotBlank() }, rememberKey) },
                enabled = passphrase.isNotBlank()
            ) {
                Text(confirmLabel)
            }
        },
        dismissButton = {
            TextButton(onClick = { onConfirm(null, false) }) {
                Text(stringResource(R.string.action_cancel))
            }
        }
    )
}
