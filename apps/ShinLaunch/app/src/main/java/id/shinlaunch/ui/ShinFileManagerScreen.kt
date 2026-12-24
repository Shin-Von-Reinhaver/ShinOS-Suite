package id.shinlaunch.ui

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.DriveFileRenameOutline
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.documentfile.provider.DocumentFile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private data class ShinFileEntry(
    val uri: Uri,
    val name: String,
    val isDirectory: Boolean,
    val size: Long,
    val mimeType: String?,
)

private fun resolveShinFolder(context: android.content.Context, treeUri: Uri, path: List<String>): DocumentFile {
    val root = DocumentFile.fromTreeUri(context, treeUri) ?: error("Folder tidak dapat dibuka.")
    return path.fold(root) { folder, segment ->
        folder.findFile(segment)?.takeIf { it.isDirectory }
            ?: error("Subfolder tidak ditemukan: $segment")
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ShinFileManagerScreen(onClose: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var treeUriText by rememberSaveable { mutableStateOf(context.getSharedPreferences("shinos_files", android.content.Context.MODE_PRIVATE).getString("tree_uri", "").orEmpty()) }
    var refreshToken by remember { mutableIntStateOf(0) }
    var pathNames by remember { mutableStateOf<List<String>>(emptyList()) }
    var entries by remember { mutableStateOf<List<ShinFileEntry>>(emptyList()) }
    var loading by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf("Pilih folder untuk mulai menjelajahi file.") }
    var query by rememberSaveable { mutableStateOf("") }
    var menuEntry by remember { mutableStateOf<ShinFileEntry?>(null) }
    var dialogMode by remember { mutableStateOf<String?>(null) }
    var dialogName by remember { mutableStateOf("") }
    var targetEntry by remember { mutableStateOf<ShinFileEntry?>(null) }
    var pendingDelete by remember { mutableStateOf<ShinFileEntry?>(null) }

    val folderPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION,
                )
            }
            treeUriText = uri.toString()
            pathNames = emptyList()
            context.getSharedPreferences("shinos_files", android.content.Context.MODE_PRIVATE).edit().putString("tree_uri", treeUriText).apply()
            message = ""
        }
    }

    LaunchedEffect(treeUriText, pathNames, refreshToken) {
        if (treeUriText.isBlank()) {
            entries = emptyList()
            return@LaunchedEffect
        }
        loading = true
        val result = withContext(Dispatchers.IO) {
            runCatching {
                resolveShinFolder(context, Uri.parse(treeUriText), pathNames)
                    .listFiles().map { file ->
                        ShinFileEntry(
                            uri = file.uri,
                            name = file.name ?: "Tanpa nama",
                            isDirectory = file.isDirectory,
                            size = file.length(),
                            mimeType = file.type,
                        )
                    }.sortedWith(compareByDescending<ShinFileEntry> { it.isDirectory }.thenBy { it.name.lowercase() })
            }
        }
        result.onSuccess {
            entries = it
            message = if (it.isEmpty()) "Folder ini kosong." else ""
        }.onFailure {
            entries = emptyList()
            message = it.message ?: "Tidak dapat membaca folder."
        }
        loading = false
    }

    val visibleEntries = remember(entries, query) {
        if (query.isBlank()) entries else entries.filter { it.name.contains(query, ignoreCase = true) }
    }

    fun mutate(action: (DocumentFile) -> String) {
        if (treeUriText.isBlank()) return
        scope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching { action(resolveShinFolder(context, Uri.parse(treeUriText), pathNames)) }
            }
            message = result.getOrElse { it.message ?: "Operasi file gagal." }
            refreshToken++
        }
    }

    Dialog(
        onDismissRequest = onClose,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            modifier = Modifier.fillMaxSize().padding(8.dp),
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surface,
        ) {
            Scaffold(
                topBar = {
                    TopAppBar(
                        title = { Text(pathNames.lastOrNull() ?: "ShinFile Manager", maxLines = 1) },
                        navigationIcon = {
                            IconButton(onClick = {
                                if (pathNames.isNotEmpty()) pathNames = pathNames.dropLast(1) else onClose()
                            }) {
                                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Kembali")
                            }
                        },
                        actions = {
                            IconButton(
                                onClick = {
                                    dialogName = ""
                                    dialogMode = "create"
                                },
                                enabled = treeUriText.isNotBlank(),
                            ) { Icon(Icons.Default.Add, contentDescription = "Buat folder") }
                            IconButton(onClick = { refreshToken++ }) {
                                Icon(Icons.Default.Refresh, contentDescription = "Muat ulang")
                            }
                        },
                    )
                },
            ) { padding ->
                Column(
                    Modifier.fillMaxSize().padding(padding).padding(horizontal = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Surface(
                        color = MaterialTheme.colorScheme.primaryContainer,
                        shape = RoundedCornerShape(20.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            Modifier.padding(16.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Icon(Icons.Default.FolderOpen, null, tint = MaterialTheme.colorScheme.onPrimaryContainer)
                            Column(Modifier.weight(1f)) {
                                Text(if (treeUriText.isBlank()) "Penyimpanan yang dipilih" else "Folder terhubung", style = MaterialTheme.typography.titleSmall)
                                Text(
                                    if (treeUriText.isBlank()) "Akses hanya ke folder yang kamu pilih."
                                    else "Akses folder tersimpan di perangkat ini.",
                                    style = MaterialTheme.typography.bodySmall,
                                )
                            }
                            Button(onClick = { folderPicker.launch(null) }) { Text("Pilih") }
                        }
                    }

                    if (entries.isNotEmpty()) {
                        OutlinedTextField(
                            value = query,
                            onValueChange = { query = it },
                            modifier = Modifier.fillMaxWidth(),
                            singleLine = true,
                            label = { Text("Cari nama file") },
                        )
                        Text(
                            "${visibleEntries.size} item",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }

                    when {
                        loading -> Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                            CircularProgressIndicator()
                        }
                        visibleEntries.isEmpty() -> Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Icon(Icons.Default.Folder, null, modifier = Modifier.size(42.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text(message.ifBlank { "Tidak ada hasil yang cocok." }, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                if (treeUriText.isBlank()) {
                                    OutlinedButton(onClick = { folderPicker.launch(null) }) { Text("Pilih folder") }
                                }
                            }
                        }
                        else -> LazyColumn(
                            Modifier.weight(1f),
                            contentPadding = PaddingValues(bottom = 24.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            items(visibleEntries, key = { it.uri.toString() }) { entry ->
                                ListItem(
                                    headlineContent = { Text(entry.name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                    supportingContent = {
                                        Text(
                                            if (entry.isDirectory) "Folder"
                                            else listOfNotNull(formatFileSize(entry.size), entry.mimeType).joinToString(" • "),
                                            maxLines = 1,
                                        )
                                    },
                                    leadingContent = {
                                        Icon(
                                            if (entry.isDirectory) Icons.Default.Folder else Icons.Default.Description,
                                            contentDescription = null,
                                            tint = if (entry.isDirectory) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    },
                                    trailingContent = {
                                        Box {
                                            IconButton(onClick = { menuEntry = entry }) {
                                                Icon(Icons.Default.MoreVert, contentDescription = "Aksi ${entry.name}")
                                            }
                                            DropdownMenu(
                                                expanded = menuEntry?.uri == entry.uri,
                                                onDismissRequest = { menuEntry = null },
                                            ) {
                                                DropdownMenuItem(
                                                    text = { Text("Ganti nama") },
                                                    leadingIcon = { Icon(Icons.Default.DriveFileRenameOutline, null) },
                                                    onClick = {
                                                        targetEntry = entry
                                                        dialogName = entry.name
                                                        dialogMode = "rename"
                                                        menuEntry = null
                                                    },
                                                )
                                                DropdownMenuItem(
                                                    text = { Text("Hapus") },
                                                    leadingIcon = { Icon(Icons.Default.Delete, null) },
                                                    onClick = {
                                                        pendingDelete = entry
                                                        menuEntry = null
                                                    },
                                                )
                                            }
                                        }
                                    },
                                    modifier = Modifier.clickable {
                                        if (!entry.isDirectory) {
                                            val intent = Intent(Intent.ACTION_VIEW).apply {
                                                setDataAndType(entry.uri, entry.mimeType ?: "*/*")
                                                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                            }
                                            runCatching { context.startActivity(intent) }
                                                .onFailure { message = "Tidak ada aplikasi yang dapat membuka file ini." }
                                        } else {
                                            pathNames = pathNames + entry.name
                                            query = ""
                                        }
                                    },
                                )
                                HorizontalDivider()
                            }
                        }
                    }
                    Text(
                        "Privasi: ShinOS tidak meminta izin penyimpanan penuh. Android hanya memberikan akses ke folder yang kamu pilih.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(bottom = 12.dp),
                    )
                }
            }
        }
    }

    if (dialogMode != null) {
        val creating = dialogMode == "create"
        AlertDialog(
            onDismissRequest = { dialogMode = null },
            title = { Text(if (creating) "Buat folder" else "Ganti nama") },
            text = {
                OutlinedTextField(
                    value = dialogName,
                    onValueChange = { dialogName = it },
                    singleLine = true,
                    label = { Text("Nama") },
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val name = dialogName.trim()
                        val target = targetEntry
                        dialogMode = null
                        mutate { folder ->
                            when {
                                name.isBlank() || name == "." || name == ".." || name.contains('/') || name.contains('\\') ->
                                    "Nama tidak valid."
                                creating -> if (folder.findFile(name) != null) "Nama sudah digunakan."
                                    else if (folder.createDirectory(name) != null) "Folder berhasil dibuat."
                                    else "Gagal membuat folder."
                                target == null -> "File tidak ditemukan."
                                else -> {
                                    val document = folder.findFile(target.name)
                                    if (document == null) "File tidak ditemukan."
                                    else if (document.renameTo(name)) "Nama berhasil diubah."
                                    else "Gagal mengubah nama. Penyedia dokumen mungkin tidak mendukung operasi ini."
                                }
                            }
                        }
                    },
                    enabled = dialogName.isNotBlank(),
                ) { Text(if (creating) "Buat" else "Simpan") }
            },
            dismissButton = { TextButton(onClick = { dialogMode = null }) { Text("Batal") } },
        )
    }

    pendingDelete?.let { entry ->
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            title = { Text("Hapus item?") },
            text = { Text("Item ${entry.name} akan dihapus dari folder yang dipilih. Tindakan ini tidak dapat diurungkan.") },
            confirmButton = {
                TextButton(onClick = {
                    pendingDelete = null
                    mutate { folder ->
                        val document = folder.findFile(entry.name)
                        if (document == null) "File tidak ditemukan."
                        else if (document.delete()) "Item berhasil dihapus."
                        else "Gagal menghapus item."
                    }
                }) { Text("Hapus") }
            },
            dismissButton = { TextButton(onClick = { pendingDelete = null }) { Text("Batal") } },
        )
    }
}

private fun formatFileSize(bytes: Long): String = when {
    bytes < 1024 -> "${bytes} B"
    bytes < 1024 * 1024 -> "%.1f KB".format(bytes / 1024.0)
    bytes < 1024L * 1024L * 1024L -> "%.1f MB".format(bytes / (1024.0 * 1024.0))
    else -> "%.2f GB".format(bytes / (1024.0 * 1024.0 * 1024.0))
}
