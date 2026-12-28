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
                    state.loading -> CircularProgressIndicator()
                    state.failed || state.metadata == null -> Text(stringResource(R.string.apk_info_failed))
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
                        Text(stringResource(R.string.apk_info_permissions), style = MaterialTheme.typography.titleMedium)
                        info.permissions.forEach { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                        Text(stringResource(R.string.apk_info_components), style = MaterialTheme.typography.titleMedium)
                        info.components.forEach { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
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
