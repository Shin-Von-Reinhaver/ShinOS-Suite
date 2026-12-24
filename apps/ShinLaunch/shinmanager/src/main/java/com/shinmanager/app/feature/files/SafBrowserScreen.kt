package com.shinmanager.app.feature.files

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ContentCut
import androidx.compose.material.icons.filled.CreateNewFolder
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DriveFileRenameOutline
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.InsertDriveFile
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.foundation.rememberScrollState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** SAF-first browser: operates only inside the folder tree explicitly selected by the user. */
@Composable
fun SafBrowserScreen(onUseAdvancedManager: () -> Unit, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val repository = remember(context) { SafStorageRepository(context) }
    val scope = rememberCoroutineScope()
    val preferences = remember(context) { context.getSharedPreferences("shinmanager_saf", 0) }
    val bookmarkUris = remember(context) { mutableStateListOf<Uri>().apply { addAll(preferences.getStringSet("bookmarks", emptySet()).orEmpty().map(Uri::parse)) } }
    var showBookmarks by remember { mutableStateOf(false) }
    var showDualPane by remember { mutableStateOf(false) }
    var treeUri by remember { mutableStateOf(preferences.getString("tree_uri", null)?.let(Uri::parse)) }
    val path = remember(treeUri) {
        mutableStateListOf<Uri>().apply {
            val storedTabs = preferences.getString("tabs", null)?.split("\n").orEmpty()
            val savedIndex = preferences.getInt("active_tab", 0).coerceIn(0, (storedTabs.size - 1).coerceAtLeast(0))
            val savedPath = storedTabs.getOrNull(savedIndex)?.split("\t")?.filter(String::isNotBlank)?.map(Uri::parse).orEmpty()
            if (savedPath.firstOrNull() == treeUri) addAll(savedPath) else treeUri?.let(::add)
        }
    }
    val tabs = remember(treeUri) {
        mutableStateListOf<List<Uri>>().apply {
            preferences.getString("tabs", null)?.split("\n")?.forEach { encoded ->
                val tabPath = encoded.split("\t").filter(String::isNotBlank).map(Uri::parse)
                if (tabPath.isNotEmpty() && tabPath.first() == treeUri) add(tabPath)
            }
            if (isEmpty()) treeUri?.let { add(listOf(it)) }
        }
    }
    var activeTab by remember(treeUri) {
        mutableStateOf(preferences.getInt("active_tab", 0).coerceIn(0, (tabs.size - 1).coerceAtLeast(0)))
    }
    fun persistTabs() {
        preferences.edit()
            .putString("tabs", tabs.joinToString("\n") { tab -> tab.joinToString("\t") { it.toString() } })
            .putInt("active_tab", activeTab)
            .apply()
    }
    fun syncActiveTab() {
        if (tabs.isNotEmpty()) {
            tabs[activeTab] = path.toList()
            persistTabs()
        }
    }
    var entries by remember { mutableStateOf<List<SafEntry>>(emptyList()) }
    var selected by remember { mutableStateOf<Uri?>(null) }
    var clipboard by remember { mutableStateOf<Uri?>(null) }
    var cutClipboard by remember { mutableStateOf(false) }
    var loading by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    var dialog by remember { mutableStateOf<String?>(null) }
    var name by remember { mutableStateOf("") }
    var refresh by remember { mutableStateOf(0) }
    var editingUri by remember { mutableStateOf<Uri?>(null) }
    var editingName by remember { mutableStateOf("") }
    var hexUri by remember { mutableStateOf<Uri?>(null) }
    var hexName by remember { mutableStateOf("") }

    val folderPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) {
            val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
            runCatching { context.contentResolver.takePersistableUriPermission(uri, flags) }
            treeUri = uri
            bookmarkUris.clear()
            preferences.edit().putString("tree_uri", uri.toString()).putStringSet("bookmarks", emptySet()).apply()
            path.clear()
            path.add(uri)
            tabs.clear()
            tabs.add(listOf(uri))
            activeTab = 0
            persistTabs()
            selected = null
            message = "Folder berhasil dihubungkan."
        }
    }

    val currentUri = path.lastOrNull()
    LaunchedEffect(treeUri, currentUri, refresh) {
        val root = treeUri
        val current = currentUri
        if (root != null && current != null) {
            loading = true
            val result = withContext(Dispatchers.IO) { repository.list(root, current) }
            entries = when (result) {
                is SafResult.Success -> result.value
                is SafResult.Failure -> {
                    message = when (result.reason) {
                        SafFailure.ACCESS_REVOKED -> "Izin folder dicabut. Pilih folder kembali."
                        SafFailure.NOT_DIRECTORY -> "Lokasi bukan folder."
                        SafFailure.NOT_FOUND -> "Folder tidak ditemukan."
                        else -> "Gagal membaca folder."
                    }
                    emptyList()
                }
            }
            loading = false
        } else entries = emptyList()
    }

    Column(modifier.fillMaxSize().padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            IconButton(onClick = {
                if (path.size > 1) { path.removeAt(path.lastIndex); selected = null; syncActiveTab(); refresh++ }
            }, enabled = path.size > 1) { Icon(Icons.Default.ArrowBack, contentDescription = "Kembali") }
            Column(Modifier.weight(1f)) {
                Text("ShinManager • SAF", style = MaterialTheme.typography.titleLarge)
                Text(currentUri?.lastPathSegment ?: "Belum ada folder dipilih", style = MaterialTheme.typography.bodySmall, maxLines = 1)
            }
            IconButton(onClick = { dialog = "create"; name = "" }, enabled = treeUri != null) {
                Icon(Icons.Default.CreateNewFolder, contentDescription = "Buat folder")
            }
        }
        if (tabs.isNotEmpty()) {
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                tabs.forEachIndexed { index, tabPath ->
                    TextButton(onClick = {
                        activeTab = index
                        path.clear()
                        path.addAll(tabPath)
                        selected = null
                        persistTabs()
                        refresh++
                    }) { Text(if (index == activeTab) "● Tab ${index + 1}" else "Tab ${index + 1}") }
                }
                TextButton(onClick = {
                    tabs.add(path.toList())
                    activeTab = tabs.lastIndex
                    selected = null
                    persistTabs()
                    refresh++
                }, enabled = tabs.size < 8) { Text("+ Tab") }
                TextButton(onClick = {
                    if (tabs.size > 1) {
                        tabs.removeAt(activeTab)
                        activeTab = (activeTab - 1).coerceAtLeast(0)
                        path.clear()
                        path.addAll(tabs[activeTab])
                        selected = null
                        persistTabs()
                        refresh++
                    }
                }, enabled = tabs.size > 1) { Text("Tutup tab") }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = { folderPicker.launch(treeUri) }) { Text(if (treeUri == null) "Pilih folder" else "Ganti folder") }
            TextButton(onClick = {
                currentUri?.let { folder ->
                    if (folder !in bookmarkUris) bookmarkUris.add(folder)
                    preferences.edit().putStringSet("bookmarks", bookmarkUris.map(Uri::toString).toSet()).apply()
                    message = "Folder ditambahkan ke bookmark."
                }
            }, enabled = currentUri != null && currentUri !in bookmarkUris) { Text("Bookmark") }
            TextButton(onClick = { showBookmarks = true }, enabled = bookmarkUris.isNotEmpty()) { Text("Tersimpan (${bookmarkUris.size})") }
            TextButton(onClick = { showDualPane = true }) { Text("Dual-pane") }
            TextButton(onClick = onUseAdvancedManager) { Text("Mode lanjutan") }
        }
        if (treeUri != null) {
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                IconButton(onClick = { clipboard = selected; cutClipboard = false; message = "Disalin. Buka folder tujuan lalu tekan Tempel." }, enabled = selected != null) {
                    Icon(Icons.Default.ContentCopy, contentDescription = "Salin")
                }
                IconButton(onClick = { clipboard = selected; cutClipboard = true; message = "Dipilih untuk dipindahkan. Buka folder tujuan lalu tekan Tempel." }, enabled = selected != null) {
                    Icon(Icons.Default.ContentCut, contentDescription = "Potong")
                }
                IconButton(onClick = { dialog = if (cutClipboard) "move" else "copy" }, enabled = clipboard != null && currentUri != null) {
                    Text("Tempel")
                }
                IconButton(
                    onClick = {
                        val entry = entries.firstOrNull { it.uri == selected }
                        if (entry != null && !entry.isDirectory) {
                            val viewIntent = Intent(Intent.ACTION_VIEW).apply {
                                setDataAndType(entry.uri, entry.mimeType ?: "*/*")
                                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                            }
                            try {
                                context.startActivity(Intent.createChooser(viewIntent, "Buka dengan"))
                            } catch (_: android.content.ActivityNotFoundException) {
                                message = "Tidak ada aplikasi yang dapat membuka file ini."
                            } catch (_: SecurityException) {
                                message = "Akses file ditolak oleh penyedia dokumen."
                            }
                        }
                    },
                    enabled = entries.any { it.uri == selected && !it.isDirectory },
                ) { Text("Buka") }
                IconButton(
                    onClick = {
                        entries.firstOrNull { it.uri == selected }?.let {
                            editingUri = it.uri
                            editingName = it.name
                        }
                    },
                    enabled = entries.any { it.uri == selected && isEditableText(it) && it.size <= 2L * 1024 * 1024 },
                ) { Text("Edit teks") }
                IconButton(onClick = {
                    entries.firstOrNull { it.uri == selected && !it.isDirectory }?.let {
                        hexUri = it.uri
                        hexName = it.name
                    }
                }, enabled = entries.any { it.uri == selected && !it.isDirectory }) { Text("Hex") }
                IconButton(onClick = { dialog = "zip" }, enabled = selected != null) { Text("ZIP") }
                IconButton(
                    onClick = { dialog = "unzip" },
                    enabled = entries.any { it.uri == selected && !it.isDirectory && it.name.endsWith(".zip", ignoreCase = true) },
                ) { Text("Ekstrak") }
                IconButton(onClick = { dialog = "rename"; name = entries.firstOrNull { it.uri == selected }?.name.orEmpty() }, enabled = selected != null) {
                    Icon(Icons.Default.DriveFileRenameOutline, contentDescription = "Ganti nama")
                }
                IconButton(onClick = { dialog = "delete" }, enabled = selected != null) {
                    Icon(Icons.Default.Delete, contentDescription = "Hapus")
                }
            }
        }
        message?.let { Text(it, color = MaterialTheme.colorScheme.secondary, style = MaterialTheme.typography.bodySmall) }
        when {
            loading -> CircularProgressIndicator()
            treeUri == null -> Text("Pilih folder melalui SAF. ShinManager hanya mengakses folder yang kamu izinkan.")
            entries.isEmpty() -> Text("Folder ini kosong.")
            else -> LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                items(entries, key = { it.uri.toString() }) { entry ->
                    val isSelected = selected == entry.uri
                    Card(modifier = Modifier.fillMaxWidth().clickable {
                        if (entry.isDirectory) { path.add(entry.uri); selected = null; syncActiveTab(); refresh++ }
                        else selected = if (isSelected) null else entry.uri
                    }) {
                        Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(if (entry.isDirectory) Icons.Default.Folder else Icons.Default.InsertDriveFile, contentDescription = null)
                            Column(Modifier.weight(1f).padding(start = 12.dp)) {
                                Text(entry.name, style = MaterialTheme.typography.bodyLarge)
                                Text(if (entry.isDirectory) "Folder" else "${entry.size} byte", style = MaterialTheme.typography.bodySmall)
                            }
                            if (isSelected) Text("Dipilih", color = MaterialTheme.colorScheme.primary)
                        }
                    }
                }
            }
        }
    }

    if (showBookmarks) {
        AlertDialog(
            onDismissRequest = { showBookmarks = false },
            title = { Text("Bookmark folder") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    bookmarkUris.toList().forEach { bookmark ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            TextButton(onClick = {
                                path.clear()
                                treeUri?.let(path::add)
                                if (bookmark != treeUri) path.add(bookmark)
                                syncActiveTab()
                                selected = null
                                showBookmarks = false
                                refresh++
                            }, modifier = Modifier.weight(1f)) {
                                Text(bookmark.lastPathSegment ?: bookmark.toString(), maxLines = 1)
                            }
                            TextButton(onClick = {
                                bookmarkUris.remove(bookmark)
                                preferences.edit().putStringSet("bookmarks", bookmarkUris.map(Uri::toString).toSet()).apply()
                            }) { Text("Hapus") }
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showBookmarks = false }) { Text("Tutup") } },
        )
    }

    if (showDualPane) SafDualPaneDialog(repository = repository, onDismiss = { showDualPane = false })

    hexUri?.let { uri ->
        SafHexViewerDialog(
            uri = uri,
            displayName = hexName,
            repository = repository,
            onDismiss = { hexUri = null },
        )
    }

    editingUri?.let { uri ->
        SafTextEditorDialog(
            uri = uri,
            displayName = editingName,
            repository = repository,
            onDismiss = { editingUri = null },
            onSaved = {
                editingUri = null
                message = "File berhasil disimpan."
                refresh++
            },
        )
    }
    dialog?.let { action ->
        AlertDialog(
            onDismissRequest = { dialog = null },
            title = { Text(when (action) {
                "create" -> "Buat folder"; "rename" -> "Ganti nama"; "delete" -> "Hapus item?"
                "copy" -> "Salin item"; "move" -> "Pindahkan item"; "zip" -> "Buat arsip ZIP"; "unzip" -> "Ekstrak arsip ZIP"; else -> "Konfirmasi"
            }) },
            text = {
                when (action) {
                    "create", "rename" -> OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Nama") }, singleLine = true)
                    "delete" -> Text("Item akan dihapus permanen dari folder yang dipilih.")
                    "copy", "move" -> Text("Lanjutkan operasi pada folder tujuan saat ini?")
                    "zip" -> Text("Item yang dipilih akan dikompres menjadi file ZIP di folder ini.")
                    "unzip" -> Text("Isi arsip akan diekstrak ke folder baru di lokasi ini. Jalur berbahaya akan ditolak.")
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    val root = treeUri
                    val current = currentUri
                    val target = selected
                    dialog = null
                    if (root == null || current == null) return@TextButton
                    loading = true
                    scope.launch {
                        val result = withContext(Dispatchers.IO) {
                            when (action) {
                                "create" -> repository.createDirectory(root, current, name)
                                "rename" -> target?.let { repository.rename(root, it, name) } ?: SafResult.Failure(SafFailure.NOT_FOUND)
                                "delete" -> target?.let { repository.delete(root, it) } ?: SafResult.Failure(SafFailure.NOT_FOUND)
                                "copy" -> clipboard?.let { repository.copy(root, it, current) } ?: SafResult.Failure(SafFailure.NOT_FOUND)
                                "move" -> clipboard?.let { repository.move(root, it, current) } ?: SafResult.Failure(SafFailure.NOT_FOUND)
                                "zip" -> target?.let { repository.createZip(root, it, current) } ?: SafResult.Failure(SafFailure.NOT_FOUND)
                                "unzip" -> target?.let { repository.extractZip(root, it, current) } ?: SafResult.Failure(SafFailure.NOT_FOUND)
                                else -> SafResult.Failure(SafFailure.UNSUPPORTED_OPERATION)
                            }
                        }
                        message = when (result) {
                            is SafResult.Success -> {
                                if (action == "copy" || action == "move") { clipboard = null; cutClipboard = false }
                                if (action == "delete" || action == "rename") selected = null
                                "Berhasil."
                            }
                            is SafResult.Failure -> "Gagal: ${result.reason}"
                        }
                        loading = false
                        refresh++
                    }
                }) { Text("Lanjutkan") }
            },
            dismissButton = { TextButton(onClick = { dialog = null }) { Text("Batal") } },
        )
    }
}

private fun isEditableText(entry: SafEntry): Boolean {
    if (entry.mimeType?.startsWith("text/") == true) return true
    val extension = entry.name.substringAfterLast(".", "").lowercase()
    return extension in setOf(
        "txt", "md", "json", "xml", "html", "htm", "css", "js", "ts", "kt", "kts",
        "java", "gradle", "properties", "yaml", "yml", "csv", "log", "sh", "py", "toml", "ini",
    )
}
