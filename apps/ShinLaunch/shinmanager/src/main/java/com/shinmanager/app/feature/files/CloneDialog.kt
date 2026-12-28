package com.shinmanager.app.feature.files

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.shinmanager.app.R
import com.shinmanager.app.feature.files.domain.PackageNames

/** Dialog kloning APK offline. Hasil disimpan di folder yang sedang dibuka; sumber tidak diubah. */
@Composable
internal fun CloneDialog(state: CloneUiState, vm: FilesViewModel) {
    val validPackage = PackageNames.isValid(state.newPackage) && state.newPackage != state.oldPackage
    AlertDialog(
        onDismissRequest = { if (!state.running) vm.closeClone() },
        title = { Text(stringResource(R.string.clone_title)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    stringResource(
                        R.string.clone_source,
                        if (state.sourceFiles.size == 1) state.sourceFiles.single().name else "${state.sourceFiles.size} APK files",
                        state.oldPackage,
                    ),
                    style = MaterialTheme.typography.bodySmall,
                )
                OutlinedTextField(
                    value = state.newPackage,
                    onValueChange = { v -> vm.updateClone { it.copy(newPackage = v.trim()) } },
                    label = { Text(stringResource(R.string.clone_new_package)) },
                    singleLine = true,
                    isError = !validPackage,
                    enabled = !state.running,
                    modifier = Modifier.fillMaxWidth(),
                )
                if (!validPackage) {
                    Text(
                        stringResource(R.string.clone_invalid_package),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
                OutlinedTextField(
                    value = state.label,
                    onValueChange = { v -> vm.updateClone { it.copy(label = v) } },
                    label = { Text(stringResource(R.string.clone_label)) },
                    singleLine = true,
                    enabled = !state.running,
                    modifier = Modifier.fillMaxWidth(),
                )
                Text(stringResource(R.string.clone_warning), style = MaterialTheme.typography.bodySmall)
                if (state.running) {
                    CircularProgressIndicator()
                    Text(stringResource(R.string.clone_working), style = MaterialTheme.typography.bodySmall)
                }
            }
        },
        confirmButton = {
            TextButton(enabled = validPackage && !state.running, onClick = vm::runClone) {
                Text(stringResource(R.string.clone_start))
            }
        },
        dismissButton = {
            TextButton(enabled = !state.running, onClick = vm::closeClone) { Text(stringResource(R.string.action_cancel)) }
        },
    )
}
