package com.shinmanager.app.feature.files

import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.util.Locale

/** Read-only SAF hex preview. Reads at most 64 KiB plus one byte to detect truncation. */
@Composable
fun SafHexViewerDialog(
    uri: Uri,
    displayName: String,
    repository: SafStorageRepository,
    onDismiss: () -> Unit,
) {
    val maxBytes = 64 * 1024
    var loading by remember(uri) { mutableStateOf(true) }
    var bytes by remember(uri) { mutableStateOf(ByteArray(0)) }
    var truncated by remember(uri) { mutableStateOf(false) }
    var error by remember(uri) { mutableStateOf<String?>(null) }

    LaunchedEffect(uri) {
        loading = true
        error = null
        val result = withContext(Dispatchers.IO) {
            runCatching {
                repository.openInput(uri).use { input ->
                    val output = ByteArrayOutputStream()
                    val buffer = ByteArray(8192)
                    while (output.size() <= maxBytes) {
                        val remaining = maxBytes + 1 - output.size()
                        val count = input.read(buffer, 0, minOf(buffer.size, remaining))
                        if (count <= 0) break
                        output.write(buffer, 0, count)
                    }
                    output.toByteArray()
                }
            }
        }
        result.onSuccess {
            truncated = it.size > maxBytes
            bytes = if (truncated) it.copyOf(maxBytes) else it
        }.onFailure { error = "Tidak dapat membaca file: ${it.message.orEmpty()}" }
        loading = false
    }

    val formatted = remember(bytes) {
        bytes.asList().chunked(16).mapIndexed { index, line ->
            val hex = line.joinToString(" ") { "%02X".format(Locale.ROOT, it.toInt() and 0xff) }
            val ascii = line.joinToString("") {
                val value = it.toInt() and 0xff
                if (value in 32..126) value.toChar().toString() else "."
            }
            "%08X  %-47s  |%s|".format(Locale.ROOT, index * 16, hex, ascii)
        }.joinToString("\n")
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Hex viewer") },
        text = {
            Column(
                Modifier.fillMaxWidth().heightIn(max = 480.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(displayName, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                when {
                    loading -> Column(
                        Modifier.fillMaxWidth().padding(20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        CircularProgressIndicator()
                        Text("Membaca data biner…", style = MaterialTheme.typography.bodySmall)
                    }
                    error != null -> Surface(color = MaterialTheme.colorScheme.errorContainer, shape = RoundedCornerShape(12.dp)) {
                        Text(error.orEmpty(), modifier = Modifier.padding(12.dp), color = MaterialTheme.colorScheme.onErrorContainer)
                    }
                    else -> {
                        Surface(color = MaterialTheme.colorScheme.surfaceContainer, shape = RoundedCornerShape(12.dp)) {
                            Text(
                                formatted.ifBlank { "(File kosong)" },
                                modifier = Modifier.fillMaxWidth().padding(12.dp),
                                fontFamily = FontFamily.Monospace,
                                fontSize = 11.sp,
                            )
                        }
                        if (truncated) Text("Pratinjau dibatasi hingga 64 KiB pertama.", style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Tutup") } },
    )
}
