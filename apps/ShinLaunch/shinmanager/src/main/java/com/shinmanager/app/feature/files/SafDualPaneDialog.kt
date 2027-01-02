package com.shinmanager.app.feature.files

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Two independent SAF trees. Transfers use URI streams and never convert URIs to filesystem paths. */
@Composable
fun SafDualPaneDialog(repository: SafStorageRepository, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var leftRoot by remember { mutableStateOf<Uri?>(null) }
    var rightRoot by remember { mutableStateOf<Uri?>(null) }
    var leftPath by remember { mutableStateOf<List<Uri>>(emptyList()) }
    var rightPath by remember { mutableStateOf<List<Uri>>(emptyList()) }
    var leftEntries by remember { mutableStateOf<List<SafEntry>>(emptyList()) }
    var rightEntries by remember { mutableStateOf<List<SafEntry>>(emptyList()) }
    var leftSelected by remember { mutableStateOf<SafEntry?>(null) }
    var rightSelected by remember { mutableStateOf<SafEntry?>(null) }
    var busy by remember { mutableStateOf(false) }
    var notice by remember { mutableStateOf("Pilih folder untuk panel kiri dan kanan.") }
    var confirmMove by remember { mutableStateOf(false) }
    var showComparison by remember { mutableStateOf(false) }
    var showContentComparison by remember { mutableStateOf(false) }
    var contentComparisonRows by remember { mutableStateOf<List<String>>(emptyList()) }
    var moveFromLeft by remember { mutableStateOf(true) }
    var leftRefresh by remember { mutableStateOf(0) }
    var rightRefresh by remember { mutableStateOf(0) }

    val leftPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) {
            runCatching { context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION) }
            leftRoot = uri
            leftPath = listOf(uri)
            leftSelected = null
        }
    }
    val rightPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) {
            runCatching { context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION) }
            rightRoot = uri
            rightPath = listOf(uri)
            rightSelected = null
        }
    }

    LaunchedEffect(leftRoot, leftPath, leftRefresh) {
        val root = leftRoot
        val folder = leftPath.lastOrNull()
        leftEntries = if (root != null && folder != null) {
            when (val result = withContext(Dispatchers.IO) { repository.list(root, folder) }) {
                is SafResult.Success -> result.value
                is SafResult.Failure -> { notice = "Panel kiri: ${result.reason}"; emptyList() }
            }
        } else emptyList()
    }
    LaunchedEffect(rightRoot, rightPath, rightRefresh) {
        val root = rightRoot
        val folder = rightPath.lastOrNull()
        rightEntries = if (root != null && folder != null) {
            when (val result = withContext(Dispatchers.IO) { repository.list(root, folder) }) {
                is SafResult.Success -> result.value
                is SafResult.Failure -> { notice = "Panel kanan: ${result.reason}"; emptyList() }
            }
        } else emptyList()
    }

    val comparisonRows = buildList {
        val rightByName = rightEntries.associateBy { it.name.lowercase() }
        val leftNames = leftEntries.map { it.name.lowercase() }.toSet()
        leftEntries.forEach { left ->
            val right = rightByName[left.name.lowercase()]
            when {
                right == null -> add("Hanya di kiri • ${left.name}")
                left.isDirectory != right.isDirectory -> add("Jenis berbeda • ${left.name}")
                !left.isDirectory && (left.size != right.size || left.lastModified != right.lastModified) ->
                    add("Metadata berbeda • ${left.name} (kiri ${left.size} B, kanan ${right.size} B)")
            }
        }
        rightEntries.filter { it.name.lowercase() !in leftNames }.forEach {
            add("Hanya di kanan • ${it.name}")
        }
    }

    fun transfer(move: Boolean, fromLeft: Boolean) {
        val sourceRoot = if (fromLeft) leftRoot else rightRoot
        val source = if (fromLeft) leftSelected else rightSelected
        val targetRoot = if (fromLeft) rightRoot else leftRoot
        val target = if (fromLeft) rightPath.lastOrNull() else leftPath.lastOrNull()
        if (sourceRoot == null || source == null || targetRoot == null || target == null) {
            notice = "Pilih item dan hubungkan kedua panel terlebih dahulu."
            return
        }
        busy = true
        scope.launch {
            val result = withContext(Dispatchers.IO) {
                if (move) repository.moveBetween(sourceRoot, source.uri, targetRoot, target)
                else repository.copyBetween(sourceRoot, source.uri, targetRoot, target)
            }
            notice = when (result) {
                is SafResult.Success -> if (move) "Berhasil dipindahkan." else "Berhasil disalin."
                is SafResult.Failure -> "Transfer gagal: ${result.reason}. Sumber tetap dipertahankan jika penghapusan gagal."
            }
            busy = false
            if (fromLeft) leftSelected = null else rightSelected = null
            leftRefresh++
            rightRefresh++
        }
    }

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        androidx.compose.material3.Surface(
            modifier = Modifier.fillMaxWidth(0.98f).fillMaxHeight(0.92f),
            shape = RoundedCornerShape(28.dp),
            color = MaterialTheme.colorScheme.surface,
            border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.72f)),
        ) {
            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text("Dual-pane manager", style = MaterialTheme.typography.titleLarge)
                        Text("Salin, pindahkan, dan bandingkan dua folder SAF.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    TextButton(onClick = onDismiss) { Text("Tutup") }
                }
                Surface(
                    color = if (busy) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceContainer,
                    shape = RoundedCornerShape(12.dp),
                ) {
                    Text(
                        notice,
                        modifier = Modifier.fillMaxWidth().padding(10.dp),
                        style = MaterialTheme.typography.bodySmall,
                        color = if (busy) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                BoxWithConstraints(Modifier.weight(1f)) {
                    val wide = maxWidth >= 700.dp
                    if (wide) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth().fillMaxHeight()) {
                            DualSafPanel("Kiri", leftPath, leftEntries, leftSelected, { leftPicker.launch(leftRoot) }, { leftPath = it; leftSelected = null }, { leftSelected = it }, Modifier.weight(1f))
                            DualSafPanel("Kanan", rightPath, rightEntries, rightSelected, { rightPicker.launch(rightRoot) }, { rightPath = it; rightSelected = null }, { rightSelected = it }, Modifier.weight(1f))
                        }
                    } else {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth().fillMaxHeight()) {
                            DualSafPanel("Kiri", leftPath, leftEntries, leftSelected, { leftPicker.launch(leftRoot) }, { leftPath = it; leftSelected = null }, { leftSelected = it }, Modifier.weight(1f))
                            DualSafPanel("Kanan", rightPath, rightEntries, rightSelected, { rightPicker.launch(rightRoot) }, { rightPath = it; rightSelected = null }, { rightSelected = it }, Modifier.weight(1f))
                        }
                    }
                }
                Surface(color = MaterialTheme.colorScheme.surfaceContainerLow, shape = RoundedCornerShape(14.dp)) {
                    Column(Modifier.fillMaxWidth().padding(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("Transfer", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            Button(onClick = { transfer(false, true) }, enabled = !busy && leftSelected != null && rightRoot != null, modifier = Modifier.weight(1f)) { Text("Kiri → Kanan") }
                            OutlinedButton(onClick = { transfer(false, false) }, enabled = !busy && rightSelected != null && leftRoot != null, modifier = Modifier.weight(1f)) { Text("Kanan → Kiri") }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            TextButton(onClick = { moveFromLeft = true; confirmMove = true }, enabled = !busy && leftSelected != null && rightRoot != null, modifier = Modifier.weight(1f)) { Text("Pindah kiri → kanan") }
                            TextButton(onClick = { moveFromLeft = false; confirmMove = true }, enabled = !busy && rightSelected != null && leftRoot != null, modifier = Modifier.weight(1f)) { Text("Pindah kanan → kiri") }
                        }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    OutlinedButton(onClick = { showComparison = true }, enabled = leftRoot != null && rightRoot != null && !busy) { Text("Bandingkan folder") }
                    OutlinedButton(onClick = {
                        val leftFiles = leftEntries.toList()
                        val rightFiles = rightEntries.associateBy { it.name.lowercase() }
                        busy = true
                        scope.launch {
                            val rows = withContext(Dispatchers.IO) {
                                val output = mutableListOf<String>()
                                var compared = 0
                                var truncated = false
                                for (left in leftFiles) {
                                    if (left.isDirectory) continue
                                    val right = rightFiles[left.name.lowercase()] ?: continue
                                    if (right.isDirectory) continue
                                    if (compared >= 50) {
                                        truncated = true
                                        break
                                    }
                                    if (left.size != right.size) {
                                        output += "Ukuran berbeda • ${left.name} (kiri ${left.size} B, kanan ${right.size} B)"
                                        continue
                                    }
                                    compared++
                                    val leftHash = repository.sha256(left.uri)
                                    val rightHash = repository.sha256(right.uri)
                                    val status = if (leftHash is SafResult.Success && rightHash is SafResult.Success) {
                                        if (leftHash.value == rightHash.value) "Isi sama" else "Isi berbeda"
                                    } else "Tidak dapat dibaca / melebihi batas 32 MiB"
                                    output += "$status • ${left.name}"
                                }
                                if (truncated) output += "Dibatasi hingga 50 file yang cocok."
                                if (output.isEmpty()) output += "Tidak ada file bernama sama untuk dibandingkan."
                                output
                            }
                            contentComparisonRows = rows
                            showContentComparison = true
                            busy = false
                        }
                    }, enabled = leftRoot != null && rightRoot != null && !busy) { Text("Bandingkan isi") }
                }
                if (busy) Text("Memproses transfer…")
            }
        }
    }
    if (showComparison) {
        AlertDialog(
            onDismissRequest = { showComparison = false },
            title = { Text("Hasil perbandingan folder") },
            text = {
                Column(Modifier.heightIn(max = 360.dp)) {
                    if (comparisonRows.isEmpty()) {
                        Text("Tidak ditemukan perbedaan berdasarkan nama, jenis, ukuran, dan waktu modifikasi.")
                    } else {
                        Text("${comparisonRows.size} perbedaan ditemukan.")
                        LazyColumn {
                            items(comparisonRows) { row ->
                                Text(row, modifier = Modifier.padding(vertical = 4.dp), style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showComparison = false }) { Text("Tutup") } },
        )
    }
    if (showContentComparison) {
        AlertDialog(
            onDismissRequest = { showContentComparison = false },
            title = { Text("Perbandingan isi file • SHA-256") },
            text = {
                Column(Modifier.heightIn(max = 360.dp)) {
                    Text("Membandingkan file dengan nama sama pada dua folder aktif; maksimal 50 file.")
                    LazyColumn {
                        items(contentComparisonRows) { row ->
                            Text(row, modifier = Modifier.padding(vertical = 4.dp), style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showContentComparison = false }) { Text("Tutup") } },
        )
    }
    if (confirmMove) {
        // A second confirmation prevents accidental cross-folder moves.
        AlertDialog(
            onDismissRequest = { confirmMove = false },
            title = { Text("Konfirmasi pemindahan") },
            text = { Text("Item terpilih akan disalin dahulu, lalu sumber dihapus hanya jika penyalinan berhasil. Pilih arah melalui tombol pindah di bawah.") },
            confirmButton = {
                TextButton(onClick = {
                    confirmMove = false
                    transfer(true, moveFromLeft)
                }) { Text("Pindahkan") }
            },
            dismissButton = { TextButton(onClick = { confirmMove = false }) { Text("Batal") } },
        )
    }
}

@Composable
private fun DualSafPanel(
    title: String,
    path: List<Uri>,
    entries: List<SafEntry>,
    selected: SafEntry?,
    onPick: () -> Unit,
    onPath: (List<Uri>) -> Unit,
    onSelect: (SafEntry?) -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        shape = RoundedCornerShape(16.dp),
    ) {
        Column(Modifier.fillMaxWidth().padding(10.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
            Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                Text("Panel $title", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                Text("${entries.size} item", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Button(onClick = onPick) { Text(if (path.isEmpty()) "Pilih folder" else "Ganti folder") }
                OutlinedButton(onClick = { if (path.size > 1) onPath(path.dropLast(1)) }, enabled = path.size > 1) { Text("Naik") }
            }
            Surface(color = MaterialTheme.colorScheme.surface, shape = RoundedCornerShape(10.dp)) {
                Text(
                    path.lastOrNull()?.lastPathSegment ?: "Belum ada folder dipilih",
                    modifier = Modifier.fillMaxWidth().padding(9.dp),
                    style = MaterialTheme.typography.bodySmall,
                    maxLines = 1,
                )
            }
            if (entries.isEmpty()) {
                Column(
                    Modifier.weight(1f).fillMaxWidth().padding(12.dp),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = androidx.compose.ui.Alignment.CenterHorizontally,
                ) {
                    Text(if (path.isEmpty()) "Pilih folder untuk mulai." else "Folder kosong.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            } else {
                LazyColumn(Modifier.weight(1f).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    items(entries, key = { it.uri.toString() }) { entry ->
                        val active = selected?.uri == entry.uri
                        Surface(
                            modifier = Modifier.fillMaxWidth().clickable {
                                if (entry.isDirectory) onPath(path + entry.uri)
                                else onSelect(if (active) null else entry)
                            },
                            color = if (active) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surface,
                            shape = RoundedCornerShape(10.dp),
                        ) {
                            Row(
                                Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 9.dp),
                                verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
                            ) {
                                Text(if (entry.isDirectory) "📁" else "📄")
                                Text(
                                    entry.name,
                                    modifier = Modifier.weight(1f).padding(start = 8.dp),
                                    style = MaterialTheme.typography.bodySmall,
                                    maxLines = 1,
                                )
                                if (!entry.isDirectory) {
                                    Text(SafMetadataFormatter.formatSize(entry.size), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                if (active) Text("✓", modifier = Modifier.padding(start = 6.dp), color = MaterialTheme.colorScheme.primary)
                            }
                        }
                    }
                }
            }
        }
    }
}
