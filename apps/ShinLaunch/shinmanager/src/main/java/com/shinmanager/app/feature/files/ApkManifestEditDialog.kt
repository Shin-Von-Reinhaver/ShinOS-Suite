package com.shinmanager.app.feature.files

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.weight
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.shinmanager.app.R

@Composable
internal fun ApkManifestEditDialog(state: ApkManifestEditUiState, vm: FilesViewModel) {
    AlertDialog(
        onDismissRequest = { if (!state.running) vm.closeApkManifestEditor() },
        title = { Text(stringResource(R.string.apk_edit_title)) },
        text = {
            Column(
                Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(state.source.name, style = MaterialTheme.typography.bodySmall)
                Text("${stringResource(R.string.app_package)}: ${state.packageName}", style = MaterialTheme.typography.bodySmall)
                OutlinedTextField(
                    value = state.appLabel,
                    onValueChange = { value -> vm.updateApkManifestEdit { it.copy(appLabel = value) } },
                    label = { Text(stringResource(R.string.apk_edit_label)) },
                    singleLine = true,
                    enabled = !state.running,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = state.versionName,
                    onValueChange = { value -> vm.updateApkManifestEdit { it.copy(versionName = value) } },
                    label = { Text(stringResource(R.string.apk_edit_version)) },
                    singleLine = true,
                    enabled = !state.running,
                    modifier = Modifier.fillMaxWidth(),
                )
                ToggleRow(
                    label = stringResource(R.string.apk_edit_debuggable),
                    checked = state.debuggable,
                    enabled = !state.running,
                    onCheckedChange = { value -> vm.updateApkManifestEdit { it.copy(debuggable = value) } },
                )
                ToggleRow(
                    label = stringResource(R.string.apk_edit_allow_backup),
                    checked = state.allowBackup,
                    enabled = !state.running,
                    onCheckedChange = { value -> vm.updateApkManifestEdit { it.copy(allowBackup = value) } },
                )
                ToggleRow(
                    label = stringResource(R.string.apk_edit_cleartext),
                    checked = state.usesCleartextTraffic,
                    enabled = !state.running,
                    onCheckedChange = { value -> vm.updateApkManifestEdit { it.copy(usesCleartextTraffic = value) } },
                )
                Text(stringResource(R.string.apk_edit_warning), style = MaterialTheme.typography.bodySmall)
                if (state.running) {
                    CircularProgressIndicator()
                    Text(stringResource(R.string.apk_edit_working), style = MaterialTheme.typography.bodySmall)
                }
            }
        },
        confirmButton = {
            TextButton(enabled = !state.running, onClick = vm::saveApkManifestEdit) {
                Text(stringResource(R.string.action_save))
            }
        },
        dismissButton = {
            TextButton(enabled = !state.running, onClick = vm::closeApkManifestEditor) {
                Text(stringResource(R.string.action_cancel))
            }
        },
    )
}

@Composable
private fun ToggleRow(
    label: String,
    checked: Boolean,
    enabled: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(label, Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = onCheckedChange, enabled = enabled)
    }
}
