package com.shinmanager.app.feature.files

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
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
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.shinmanager.app.R

@Composable
internal fun FileHashDialog(state: FileHashUiState, vm: FilesViewModel) {
    val context = LocalContext.current
    AlertDialog(
        onDismissRequest = vm::closeFileHashes,
        title = { Text(stringResource(R.string.file_hash_title)) },
        text = {
            Column(
                Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(state.source.name, style = MaterialTheme.typography.titleSmall)
                when {
                    state.loading -> CircularProgressIndicator()
                    state.failed || state.hashes == null -> Text(stringResource(R.string.file_hash_failed))
                    else -> {
                        Text(stringResource(R.string.file_hash_bytes, state.bytesRead))
                        HashLine("MD5", state.hashes.md5, context)
                        HashLine("SHA-1", state.hashes.sha1, context)
                        HashLine("SHA-256", state.hashes.sha256, context)
                        HashLine("SHA-512", state.hashes.sha512, context)
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = vm::closeFileHashes) { Text(stringResource(R.string.action_cancel)) }
        },
    )
}

@Composable
private fun HashLine(label: String, value: String, context: Context) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Column(Modifier.weight(1f)) {
            Text(label, style = MaterialTheme.typography.labelMedium)
            Text(value, style = MaterialTheme.typography.bodySmall)
        }
        TextButton(onClick = {
            val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            clipboard.setPrimaryClip(ClipData.newPlainText(label, value))
        }) {
            Text(stringResource(R.string.action_copy))
        }
    }
}
