package com.shinmanager.app.feature.files

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import java.text.DateFormat
import java.util.Date

@Composable
fun SafFileInfoDialog(entry: SafEntry, onDismiss: () -> Unit) {
    val modified = if (entry.lastModified > 0L) DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(entry.lastModified)) else "Tidak tersedia"
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Informasi file") },
        text = {
            Column(Modifier.fillMaxWidth()) {
                InfoLine("Nama", entry.name)
                InfoLine("Jenis", if (entry.isDirectory) "Folder" else entry.mimeType ?: "Tidak diketahui")
                InfoLine("Ukuran", if (entry.isDirectory) "—" else SafMetadataFormatter.formatSize(entry.size))
                InfoLine("Diubah", modified)
                InfoLine("Lokasi dokumen", entry.uri.toString())
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Tutup") } },
    )
}

@Composable
private fun InfoLine(label: String, value: String) {
    Column {
        Text(label, style = androidx.compose.material3.MaterialTheme.typography.labelSmall)
        Text(value, style = androidx.compose.material3.MaterialTheme.typography.bodyMedium)
    }
}
