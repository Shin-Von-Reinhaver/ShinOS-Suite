package com.shinmanager.app.feature.files

import android.net.Uri
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Small UTF-8 editor for SAF documents; file content is never converted to a filesystem path. */
@Composable
fun SafTextEditorDialog(
    uri: Uri,
    displayName: String,
    repository: SafStorageRepository,
    onDismiss: () -> Unit,
    onSaved: () -> Unit,
) {
    var content by remember(uri) { mutableStateOf("") }
    var loading by remember(uri) { mutableStateOf(true) }
    var saving by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()

    LaunchedEffect(uri) {
        loading = true
        val result = withContext(Dispatchers.IO) {
            runCatching { repository.openInput(uri).bufferedReader(Charsets.UTF_8).use { it.readText() } }
        }
        result.onSuccess { content = it }.onFailure { error = "Tidak dapat membaca file: ${it.message.orEmpty()}" }
        loading = false
    }

    AlertDialog(
        onDismissRequest = { if (!saving) onDismiss() },
        title = { Text("Edit • $displayName") },
        text = {
            Column {
                if (loading) CircularProgressIndicator()
                else OutlinedTextField(
                    value = content,
                    onValueChange = { content = it },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 220.dp, max = 420.dp),
                    label = { Text("UTF-8") },
                    minLines = 8,
                    maxLines = 18,
                )
                error?.let { Text(it) }
            }
        },
        confirmButton = {
            TextButton(enabled = !loading && !saving && error == null, onClick = {
                saving = true
                scope.launch {
                    val result = withContext(Dispatchers.IO) {
                        runCatching {
                            repository.openOutput(uri).bufferedWriter(Charsets.UTF_8).use { it.write(content) }
                        }
                    }
                    saving = false
                    result.onSuccess { onSaved() }
                        .onFailure { error = "Gagal menyimpan file: ${it.message.orEmpty()}" }
                }
            }) { Text(if (saving) "Menyimpan…" else "Simpan") }
        },
        dismissButton = { TextButton(enabled = !saving, onClick = onDismiss) { Text("Tutup") } },
    )
}