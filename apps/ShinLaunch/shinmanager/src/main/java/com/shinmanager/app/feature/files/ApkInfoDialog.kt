package com.shinmanager.app.feature.files

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.shinmanager.app.R

@Composable
internal fun ApkInfoDialog(state: ApkInfoUiState, vm: FilesViewModel) {
    AlertDialog(
        onDismissRequest = vm::closeApkInfo,
        title = { Text(stringResource(R.string.apk_info_title)) },
        text = {
            Column(
                Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                ) {
                    Text(
                        state.source.name,
                        modifier = Modifier.padding(14.dp),
                        style = MaterialTheme.typography.titleMedium,
                    )
                }
                when {
                    state.loading -> Column(
                        Modifier.fillMaxWidth().padding(vertical = 20.dp),
                        horizontalAlignment = androidx.compose.ui.Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        CircularProgressIndicator()
                        Text("Menganalisis struktur APK…", style = MaterialTheme.typography.bodySmall)
                    }
                    state.failed || state.metadata == null -> Surface(
                        color = MaterialTheme.colorScheme.errorContainer,
                        shape = RoundedCornerShape(12.dp),
                    ) {
                        Text(
                            stringResource(R.string.apk_info_failed),
                            modifier = Modifier.padding(12.dp),
                            color = MaterialTheme.colorScheme.onErrorContainer,
                        )
                    }
                    else -> {
                        val info = state.metadata
                        InfoLine(stringResource(R.string.apk_info_package), info.packageName)
                        InfoLine(stringResource(R.string.apk_info_version), info.versionName ?: "—")
                        InfoLine(stringResource(R.string.apk_info_version_code), info.versionCode ?: "—")
                        InfoLine(stringResource(R.string.apk_info_split), info.splitName ?: "Base APK")
                        InfoLine(stringResource(R.string.apk_info_min_sdk), info.minSdk ?: "—")
                        InfoLine(stringResource(R.string.apk_info_target_sdk), info.targetSdk ?: "—")
                        InfoLine(stringResource(R.string.apk_info_label), info.appLabel ?: "—")
                        InfoLine(stringResource(R.string.apk_info_dex), info.dexFiles.joinToString().ifBlank { "—" })
                        InfoLine(stringResource(R.string.apk_info_entries), info.zipEntryCount.toString())
                        InfoLine(stringResource(R.string.apk_info_resources), "${info.resourceTableBytes} bytes")
                        InfoLine(stringResource(R.string.apk_info_signature), stringResource(if (info.signatureVerified) R.string.apk_info_signature_valid else R.string.apk_info_signature_invalid))
                        InfoLine(stringResource(R.string.apk_info_certificate), info.signerCertificateSha256 ?: "—")
                        InfoLine(stringResource(R.string.apk_info_schemes), listOfNotNull(if (info.v1Signature) "V1" else null, if (info.v2Signature) "V2" else null, if (info.v3Signature) "V3" else null).joinToString().ifBlank { "—" })
                        Surface(color = MaterialTheme.colorScheme.surfaceContainerLow, shape = RoundedCornerShape(12.dp)) {
                            Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                                Text(stringResource(R.string.apk_info_permissions), style = MaterialTheme.typography.titleSmall)
                                if (info.permissions.isEmpty()) Text("Tidak ada permission yang terdaftar.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                info.permissions.forEach { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                            }
                        }
                        Surface(color = MaterialTheme.colorScheme.surfaceContainerLow, shape = RoundedCornerShape(12.dp)) {
                            Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                                Text(stringResource(R.string.apk_info_components), style = MaterialTheme.typography.titleSmall)
                                if (info.components.isEmpty()) Text("Tidak ada komponen yang terdaftar.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                info.components.forEach { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = vm::closeApkInfo) { Text(stringResource(R.string.action_cancel)) }
        },
    )
}

@Composable
private fun InfoLine(label: String, value: String) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.bodyMedium)
    }
}
