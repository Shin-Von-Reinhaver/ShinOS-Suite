package com.shinmanager.app.feature.files

import android.content.Intent
import android.text.format.Formatter
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.Surface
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
    var showFileInfo by remember { mutableStateOf(false) }
    var zipBrowserName by remember { mutableStateOf("") }
    var zipBrowserEntries by remember { mutableStateOf<List<SafZipEntryInfo>>(emptyList()) }
    var showZipBrowser by remember { mutableStateOf(false) }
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
    val multiSelected = remember { mutableStateListOf<Uri>() }
    var clipboard by remember { mutableStateOf<Uri?>(null) }
    var clipboardUris by remember { mutableStateOf<List<Uri>>(emptyList()) }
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
    var searchQuery by remember { mutableStateOf("") }
    var recursiveSearch by remember { mutableStateOf(false) }
    var recursiveMatches by remember { mutableStateOf<List<SafSearchMatch>>(emptyList()) }
    var recursiveSummary by remember { mutableStateOf<SafSearchSummary?>(null) }
    var recursiveLoading by remember { mutableStateOf(false) }
    var showHidden by remember { mutableStateOf(preferences.getBoolean("show_hidden", false)) }
    val visibleEntries = entries.filter { it.name.contains(searchQuery.trim(), ignoreCase = true) }

    val folderPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) {
            val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
            val persisted = try {
                context.contentResolver.takePersistableUriPermission(uri, flags)
                true
            } catch (_: Exception) {
                false
            }
            if (!persisted) {
                message = "Android tidak memberikan izin folder permanen. Pilih folder lain atau coba lagi."
                return@rememberLauncherForActivityResult
            }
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
    LaunchedEffect(treeUri, currentUri, refresh, showHidden) {
        val root = treeUri
        val current = currentUri
        if (root != null && current != null) {
            loading = true
            val result = withContext(Dispatchers.IO) { repository.list(root, current, showHidden) }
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

    LaunchedEffect(treeUri, currentUri, searchQuery, recursiveSearch, refresh, showHidden) {
        val root = treeUri
        val current = currentUri
        val query = searchQuery.trim()
        if (recursiveSearch && root != null && current != null && query.length >= 2) {
            recursiveLoading = true
            val result = withContext(Dispatchers.IO) { repository.searchRecursively(root, current, query, showHidden = showHidden) }
            when (result) {
                is SafResult.Success -> { recursiveMatches = result.value.matches; recursiveSummary = result.value }
                is SafResult.Failure -> {
                    recursiveMatches = emptyList()
                    recursiveSummary = null
                    message = "Pencarian gagal: ${result.reason}"
                }
            }
            recursiveLoading = false
        } else {
            recursiveMatches = emptyList()
            recursiveSummary = null
            recursiveLoading = false
        }
    }

    Column(modifier.fillMaxSize().padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Surface(color = MaterialTheme.colorScheme.surface, shape = RoundedCornerShape(18.dp), border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f)) ) {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                IconButton(onClick = {
                    if (path.size > 1) { path.removeAt(path.lastIndex); selected = null; syncActiveTab(); refresh++ }
                }, enabled = path.size > 1) { Icon(Icons.Default.ArrowBack, contentDescription = "Kembali") }
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text("ShinManager", style = MaterialTheme.typography.titleMedium)
                    Text(currentUri?.lastPathSegment ?: "Pilih folder untuk mulai", style = MaterialTheme.typography.bodySmall, maxLines = 1, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                IconButton(onClick = { dialog = "create"; name = "" }, enabled = treeUri != null) {
                    Icon(Icons.Default.CreateNewFolder, contentDescription = "Buat folder")
                }
            }
        }
        Surface(
            color = MaterialTheme.colorScheme.primary.copy(alpha = 0.08f),
            shape = RoundedCornerShape(12.dp),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.20f)),
        ) {
            Text(
                if (treeUri != null) "AKSES SAF AKTIF  •  Hanya folder yang kamu pilih" else "MODE PRIVAT  •  Pilih folder untuk mulai",
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.primary,
            )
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
        Surface(color = MaterialTheme.colorScheme.surfaceContainerLow, shape = RoundedCornerShape(14.dp)) {
            Row(
                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 6.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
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
        }
        if (treeUri != null) {
            Surface(color = MaterialTheme.colorScheme.surfaceContainerLow, shape = RoundedCornerShape(14.dp)) {
                Row(
                    Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 4.dp, vertical = 2.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                IconButton(onClick = { clipboard = selected; clipboardUris = if (multiSelected.isNotEmpty()) multiSelected.toList() else listOfNotNull(selected); cutClipboard = false; message = "Disalin ${clipboardUris.size} item. Buka folder tujuan lalu tekan Tempel." }, enabled = selected != null || multiSelected.isNotEmpty()) {
                    Icon(Icons.Default.ContentCopy, contentDescription = "Salin")
                }
                IconButton(onClick = { clipboard = selected; clipboardUris = if (multiSelected.isNotEmpty()) multiSelected.toList() else listOfNotNull(selected); cutClipboard = true; message = "Dipilih ${clipboardUris.size} item untuk dipindahkan." }, enabled = selected != null || multiSelected.isNotEmpty()) {
                    Icon(Icons.Default.ContentCut, contentDescription = "Potong")
                }
                IconButton(onClick = { dialog = if (clipboardUris.size > 1) { if (cutClipboard) "batchMove" else "batchCopy" } else if (cutClipboard) "move" else "copy" }, enabled = clipboardUris.isNotEmpty() && currentUri != null) {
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
                IconButton(onClick = { showFileInfo = true }, enabled = entries.any { it.uri == selected }) {
                    Text("Info")
                }
                IconButton(onClick = { dialog = "zip" }, enabled = selected != null) { Text("ZIP") }
                IconButton(
                    onClick = {
                        val archive = entries.firstOrNull { it.uri == selected }
                        if (archive != null) {
                            loading = true
                            scope.launch {
                                val result = withContext(Dispatchers.IO) { repository.listZipEntries(archive.uri) }
                                when (result) {
                                    is SafResult.Success -> {
                                        zipBrowserName = archive.name
                                        zipBrowserEntries = result.value
                                        showZipBrowser = true
                                    }
                                    is SafResult.Failure -> message = "Tidak dapat membaca isi ZIP: ${result.reason}. Arsip mungkin rusak atau melewati batas keamanan."
                                }
                                loading = false
                            }
                        }
                    },
                    enabled = entries.any { it.uri == selected && !it.isDirectory && it.name.endsWith(".zip", ignoreCase = true) },
                ) { Text("Isi ZIP") }
                IconButton(
                    onClick = { dialog = "unzip" },
                    enabled = entries.any { it.uri == selected && !it.isDirectory && it.name.endsWith(".zip", ignoreCase = true) },
                ) { Text("Ekstrak") }
                IconButton(onClick = { dialog = "rename"; name = entries.firstOrNull { it.uri == selected }?.name.orEmpty() }, enabled = selected != null) {
                    Icon(Icons.Default.DriveFileRenameOutline, contentDescription = "Ganti nama")
                }
                IconButton(onClick = { dialog = if (multiSelected.isNotEmpty()) "batchDelete" else "delete" }, enabled = selected != null || multiSelected.isNotEmpty()) {
                    Icon(Icons.Default.Delete, contentDescription = "Hapus")
                }
                }
            }
        }
        if (treeUri != null) {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                modifier = Modifier.fillMaxWidth(),
                label = { Text(if (recursiveSearch) "Cari di semua subfolder" else "Cari di folder ini") },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
            )
            Surface(color = MaterialTheme.colorScheme.surfaceContainerLow, shape = RoundedCornerShape(12.dp)) {
                Column(Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 4.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = recursiveSearch, onCheckedChange = { recursiveSearch = it })
                        Text("Termasuk subfolder", style = MaterialTheme.typography.bodySmall)
                        if (recursiveSearch && searchQuery.trim().length < 2) {
                            Text(" • minimal 2 karakter", style = MaterialTheme.typography.labelSmall)
                        }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(
                            checked = showHidden,
                            onCheckedChange = {
                                showHidden = it
                                preferences.edit().putBoolean("show_hidden", it).apply()
                            },
                        )
                        Text("Tampilkan file tersembunyi", style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }
        message?.let {
            Surface(color = MaterialTheme.colorScheme.secondaryContainer, shape = RoundedCornerShape(12.dp)) {
                Text(it, modifier = Modifier.fillMaxWidth().padding(10.dp), color = MaterialTheme.colorScheme.onSecondaryContainer, style = MaterialTheme.typography.bodySmall)
            }
        }
        when {
            loading || recursiveLoading -> CircularProgressIndicator()
            treeUri == null -> Text("Pilih folder melalui SAF. ShinManager hanya mengakses folder yang kamu izinkan.")
            recursiveSearch && searchQuery.trim().length < 2 -> Text("Ketik minimal 2 karakter untuk mencari di seluruh subfolder.")
            recursiveSearch && recursiveMatches.isEmpty() -> Text(if (recursiveSummary?.truncated == true) "Batas pencarian tercapai; tidak ada kecocokan pada bagian yang sempat dipindai." else "Tidak ada hasil pencarian di folder dan subfolder.")
            recursiveSearch -> Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                recursiveSummary?.let { summary ->
                    Text("Ditemukan ${summary.matches.size} • Dipindai ${summary.scannedEntries} • Folder tidak dapat diakses ${summary.inaccessibleDirectories}" + if (summary.truncated) " • Hasil dibatasi" else "", style = MaterialTheme.typography.bodySmall)
                }
                LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                items(recursiveMatches, key = { it.entry.uri.toString() }) { match ->
                    Card(shape = RoundedCornerShape(18.dp), border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f)), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.62f)), modifier = Modifier.fillMaxWidth().clickable {
                        path.clear()
                        path.addAll(match.parentPath)
                        if (match.entry.isDirectory) {
                            path.add(match.entry.uri)
                            selected = null
                        } else selected = match.entry.uri
                        recursiveSearch = false
                        syncActiveTab()
                        refresh++
                    }) {
                        Column(Modifier.fillMaxWidth().padding(12.dp)) {
                            Text(match.entry.name, style = MaterialTheme.typography.bodyLarge)
                            Text(match.parentPath.joinToString("/") { it.lastPathSegment?.substringAfterLast(':') ?: "Folder" }, style = MaterialTheme.typography.bodySmall, maxLines = 1)
                            Text(if (match.entry.isDirectory) "Folder" else "${match.entry.size} byte", style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
                }
            }
            entries.isEmpty() -> Text("Folder ini kosong.")
            visibleEntries.isEmpty() -> Text("Tidak ada file atau folder yang cocok.")
            else -> LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                items(visibleEntries, key = { it.uri.toString() }) { entry ->
                    val isSelected = selected == entry.uri
                    val marked = isSelected || entry.uri in multiSelected
                    Card(
                        modifier = Modifier.fillMaxWidth().clickable {
                            if (entry.isDirectory) {
                                path.add(entry.uri)
                                selected = null
                                syncActiveTab()
                                refresh++
                            } else {
                                selected = if (isSelected) null else entry.uri
                            }
                        },
                        shape = RoundedCornerShape(18.dp),
                        colors = CardDefaults.cardColors(
                            containerColor = if (marked) {
                                MaterialTheme.colorScheme.secondaryContainer
                            } else {
                                MaterialTheme.colorScheme.surfaceContainerLow
                            },
                        ),
                    ) {
                        Row(
                            Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Surface(
                                modifier = Modifier.size(42.dp),
                                shape = RoundedCornerShape(14.dp),
                                color = if (entry.isDirectory) {
                                    MaterialTheme.colorScheme.primaryContainer
                                } else {
                                    MaterialTheme.colorScheme.surfaceVariant
                                },
                            ) {
                                Icon(
                                    if (entry.isDirectory) Icons.Default.Folder else Icons.Default.InsertDriveFile,
                                    contentDescription = null,
                                    modifier = Modifier.padding(10.dp),
                                    tint = if (entry.isDirectory) {
                                        MaterialTheme.colorScheme.onPrimaryContainer
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    },
                                )
                            }
                            Column(Modifier.weight(1f).padding(start = 12.dp)) {
                                Text(
                                    entry.name,
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                )
                                Text(
                                    if (entry.isDirectory) "Folder" else
                                        "${Formatter.formatShortFileSize(context, entry.size.coerceAtLeast(0L))} • ${entry.mimeType ?: "tipe tidak diketahui"}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                )
                            }
                            Checkbox(
                                checked = entry.uri in multiSelected,
                                onCheckedChange = { checked ->
                                    if (checked && entry.uri !in multiSelected) multiSelected.add(entry.uri)
                                    else if (!checked) multiSelected.remove(entry.uri)
                                },
                            )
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

    if (showFileInfo) {
        entries.firstOrNull { it.uri == selected }?.let { entry ->
            SafFileInfoDialog(entry = entry, onDismiss = { showFileInfo = false })
        } ?: run { showFileInfo = false }
    }

    if (showDualPane) SafDualPaneDialog(repository = repository, onDismiss = { showDualPane = false })

    if (showZipBrowser) {
        SafZipBrowserDialog(
            archiveName = zipBrowserName,
            entries = zipBrowserEntries,
            onDismiss = { showZipBrowser = false },
        )
    }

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
                "copy" -> "Salin item"; "move" -> "Pindahkan item"; "batchCopy" -> "Salin banyak item"; "batchMove" -> "Pindahkan banyak item"; "batchDelete" -> "Hapus banyak item?"; "zip" -> "Buat arsip ZIP"; "unzip" -> "Ekstrak arsip ZIP"; else -> "Konfirmasi"
            }) },
            text = {
                when (action) {
                    "create", "rename" -> OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Nama") }, singleLine = true)
                    "delete" -> Text("Item akan dihapus permanen dari folder yang dipilih.")
                    "copy", "move" -> Text("Lanjutkan operasi pada folder tujuan saat ini?")
                    "batchCopy", "batchMove" -> Text("${multiSelected.size} item akan ${if (action == "batchCopy") "disalin" else "dipindahkan"} ke folder ini.")
                    "batchDelete" -> Text("${multiSelected.size} item terpilih akan dihapus permanen.")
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
                                "copy" -> clipboardUris.firstOrNull()?.let { repository.copy(root, it, current) } ?: SafResult.Failure(SafFailure.NOT_FOUND)
                                "move" -> clipboardUris.firstOrNull()?.let { repository.move(root, it, current) } ?: SafResult.Failure(SafFailure.NOT_FOUND)
                                "batchCopy", "batchMove" -> {
                                    var completed = 0
                                    val failedNames = mutableListOf<String>()
                                    clipboardUris.toList().forEach { uri ->
                                        val itemResult = if (action == "batchCopy") repository.copy(root, uri, current) else repository.move(root, uri, current)
                                        if (itemResult is SafResult.Success) completed++
                                        else failedNames += entries.firstOrNull { it.uri == uri }?.name ?: uri.lastPathSegment.orEmpty()
                                    }
                                    SafResult.Success(
                                        "Selesai: ${completed} berhasil, ${failedNames.size} gagal" +
                                            if (failedNames.isEmpty()) "." else ". Gagal: ${failedNames.take(5).joinToString(", ")}" +
                                                if (failedNames.size > 5) " dan ${failedNames.size - 5} lainnya." else "."
                                    )
                                }
                                "batchDelete" -> {
                                    val selectedUris = multiSelected.toList()
                                    var completed = 0
                                    val failedNames = mutableListOf<String>()
                                    selectedUris.forEach { uri ->
                                        if (repository.delete(root, uri) is SafResult.Success) completed++
                                        else failedNames += entries.firstOrNull { it.uri == uri }?.name ?: uri.lastPathSegment.orEmpty()
                                    }
                                    SafResult.Success(
                                        "Selesai: ${completed} berhasil, ${failedNames.size} gagal" +
                                            if (failedNames.isEmpty()) "." else ". Gagal: ${failedNames.take(5).joinToString(", ")}" +
                                                if (failedNames.size > 5) " dan ${failedNames.size - 5} lainnya." else "."
                                    )
                                }
                                "zip" -> target?.let { repository.createZip(root, it, current) } ?: SafResult.Failure(SafFailure.NOT_FOUND)
                                "unzip" -> target?.let { repository.extractZip(root, it, current) } ?: SafResult.Failure(SafFailure.NOT_FOUND)
                                else -> SafResult.Failure(SafFailure.UNSUPPORTED_OPERATION)
                            }
                        }
                        message = when (result) {
                            is SafResult.Success -> {
                                if (action == "copy" || action == "move") { clipboard = null; clipboardUris = emptyList(); cutClipboard = false }
                                if (action == "batchCopy" || action == "batchMove" || action == "batchDelete") { multiSelected.clear(); clipboardUris = emptyList(); selected = null }
                                if (action == "delete" || action == "rename") selected = null
                                if (action == "batchCopy" || action == "batchMove" || action == "batchDelete") result.value.toString() else "Berhasil."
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
