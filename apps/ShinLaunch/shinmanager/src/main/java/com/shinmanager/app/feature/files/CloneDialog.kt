package com.shinmanager.app.feature.files

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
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
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    shape = RoundedCornerShape(16.dp),
                ) {
                    Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("APK sumber", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                        Text(
                            stringResource(
                                R.string.clone_source,
                                if (state.sourceFiles.size == 1) state.sourceFiles.single().name else "${state.sourceFiles.size} APK files",
                                state.oldPackage,
                            ),
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                }
                OutlinedTextField(
                    value = state.newPackage,
                    onValueChange = { v -> vm.updateClone { it.copy(newPackage = v.trim()) } },
                    label = { Text(stringResource(R.string.clone_new_package)) },
                    supportingText = { Text("Gunakan format nama paket Android, misalnya com.example.app.") },
                    singleLine = true,
                    isError = !validPackage,
                    enabled = !state.running,
                    shape = RoundedCornerShape(14.dp),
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
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth(),
                )
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    shape = RoundedCornerShape(14.dp),
                ) {
                    Text(
                        stringResource(R.string.clone_warning),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(12.dp),
                    )
                }
                if (state.running) {
                    Surface(
                        color = MaterialTheme.colorScheme.secondaryContainer,
                        shape = RoundedCornerShape(14.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            CircularProgressIndicator()
                            Text(stringResource(R.string.clone_working), style = MaterialTheme.typography.bodyMedium)
                        }
                    }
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
