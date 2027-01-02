package id.shinlaunch.ui

import androidx.compose.material3.TextButton
import androidx.compose.material.icons.filled.Palette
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
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ContentCut
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.DriveFileRenameOutline
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.*
import androidx.compose.material3.ListItemDefaults
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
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
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

private data class ShinFileEntry(
    val uri: Uri,
    val name: String,
    val isDirectory: Boolean,
    val size: Long,
    val mimeType: String?,
)

private data class ShinClipboardEntry(
    val uri: Uri,
    val name: String,
    val isDirectory: Boolean,
    val mimeType: String?,
    val sourcePath: List<String>,
    val sourceTreeUri: Uri,
    val move: Boolean,
)

private fun uniqueDocumentName(folder: DocumentFile, requestedName: String): String {
    if (folder.findFile(requestedName) == null) return requestedName
    val dot = requestedName.lastIndexOf('.')
    val stem = if (dot > 0) requestedName.substring(0, dot) else requestedName
    val extension = if (dot > 0) requestedName.substring(dot) else ""
    var index = 1
    var candidate: String
    do {
        candidate = "$stem ($index)$extension"
        index++
    } while (folder.findFile(candidate) != null)
    return candidate
}

private fun copyDocumentInto(
    context: android.content.Context,
    source: DocumentFile,
    destination: DocumentFile,
    requestedName: String,
    guard: LegacySafOperationGuard = LegacySafOperationGuard(),
    depth: Int = 0,
): DocumentFile {
    guard.enter(depth)
    val name = uniqueDocumentName(destination, requestedName)
    if (source.isDirectory) {
        val target = destination.createDirectory(name) ?: error("Tidak dapat membuat folder tujuan: $name")
        try {
            source.listFiles().forEach { child ->
                copyDocumentInto(context, child, target, child.name ?: "Tanpa nama", guard, depth + 1)
            }
        } catch (error: Exception) {
            target.delete()
            throw error
        }
        return target
    }

    val target = destination.createFile(source.type ?: "application/octet-stream", name)
        ?: error("Tidak dapat membuat file tujuan: $name")
    try {
        val input = context.contentResolver.openInputStream(source.uri)
            ?: error("Tidak dapat membaca file sumber: ${source.name}")
        val output = context.contentResolver.openOutputStream(target.uri, "w")
            ?: error("Tidak dapat menulis file tujuan: $name")
        input.use { inputStream ->
            output.use { outputStream ->
                val buffer = ByteArray(64 * 1024)
                while (true) {
                    val read = inputStream.read(buffer)
                    if (read < 0) break
                    guard.addBytes(read)
                    outputStream.write(buffer, 0, read)
                }
            }
        }
    } catch (error: Exception) {
        target.delete()
        throw error
    }
    return target
}



private fun zipDocumentTree(
    context: android.content.Context,
    source: DocumentFile,
    zip: ZipOutputStream,
    entryPath: String,
    guard: LegacySafOperationGuard = LegacySafOperationGuard(),
    depth: Int = 0,
) {
    guard.enter(depth)
    if (source.isDirectory) {
        val directoryPath = if (entryPath.endsWith("/")) entryPath else entryPath + "/"
        zip.putNextEntry(ZipEntry(directoryPath))
        zip.closeEntry()
        source.listFiles().forEach { child ->
            val childName = child.name ?: error("Item tanpa nama tidak dapat diarsipkan.")
            zipDocumentTree(context, child, zip, directoryPath + childName, guard, depth + 1)
        }
    } else {
        zip.putNextEntry(ZipEntry(entryPath))
        val input = context.contentResolver.openInputStream(source.uri) ?: error("Tidak dapat membaca file sumber.")
        input.use { stream ->
            val buffer = ByteArray(64 * 1024)
            while (true) {
                val read = stream.read(buffer)
                if (read < 0) break
                guard.addBytes(read)
                zip.write(buffer, 0, read)
            }
        }
        zip.closeEntry()
    }
}

private fun createSafZip(context: android.content.Context, parent: DocumentFile, source: DocumentFile): String {
    val baseName = source.name ?: "Archive"
    val zipName = uniqueDocumentName(parent, baseName + ".zip")
    val target = parent.createFile("application/zip", zipName) ?: error("Tidak dapat membuat arsip ZIP.")
    try {
        val output = context.contentResolver.openOutputStream(target.uri, "w") ?: error("Tidak dapat membuka arsip untuk ditulis.")
        output.use { stream -> ZipOutputStream(stream.buffered()).use { zip -> zipDocumentTree(context, source, zip, baseName, LegacySafOperationGuard()) } }
    } catch (error: Exception) {
        target.delete()
        throw error
    }
    return "Arsip berhasil dibuat: " + zipName
}

private fun safeZipSegments(rawName: String): List<String>? {
    if (rawName.startsWith("/") || rawName.startsWith("\\\\") || rawName.contains('\\')) return null
    val normalized = rawName.trimEnd('/')
    if (normalized.isBlank()) return null
    val segments = normalized.split('/')
    if (segments.any { it.isBlank() || it == "." || it == ".." || it.contains(':') || it.contains('\u0000') }) return null
    return segments
}

private fun extractSafZip(context: android.content.Context, parent: DocumentFile, archive: DocumentFile): String {
    val baseName = archive.name.orEmpty().substringBeforeLast('.').ifBlank { "Extracted" }
    val folderName = uniqueDocumentName(parent, baseName)
    val destination = parent.createDirectory(folderName) ?: error("Tidak dapat membuat folder ekstraksi.")
    var count = 0
    val guard = LegacySafOperationGuard()
    try {
        val input = context.contentResolver.openInputStream(archive.uri) ?: error("Tidak dapat membaca arsip ZIP.")
        input.use { raw ->
            ZipInputStream(raw.buffered()).use { zip ->
                while (true) {
                    val entry = zip.nextEntry ?: break
                    count++
                    val segments = safeZipSegments(entry.name) ?: error("Arsip berisi jalur file yang tidak aman.")
                    val isDirectory = entry.isDirectory || entry.name.endsWith("/")
                    val depth = if (isDirectory) segments.size else segments.size - 1
                    guard.enter(depth)
                    var folder = destination
                    segments.dropLast(1).forEach { segment ->
                        val existing = folder.findFile(segment)
                        folder = existing?.takeIf { it.isDirectory }
                            ?: if (existing == null) folder.createDirectory(segment) ?: error("Tidak dapat membuat folder.")
                            else error("Struktur arsip bertabrakan dengan file yang sudah ada.")
                    }
                    val leaf = segments.last()
                    if (isDirectory) {
                        if (folder.findFile(leaf) == null && folder.createDirectory(leaf) == null) error("Tidak dapat membuat folder.")
                        // Drain malformed directory payloads too, so they count against the expansion budget.
                        val buffer = ByteArray(64 * 1024)
                        while (true) {
                            val read = zip.read(buffer)
                            if (read < 0) break
                            guard.addBytes(read)
                        }
                    } else {
                        val safeName = uniqueDocumentName(folder, leaf)
                        val outputFile = folder.createFile("application/octet-stream", safeName) ?: error("Tidak dapat membuat file.")
                        try {
                            val output = context.contentResolver.openOutputStream(outputFile.uri, "w") ?: error("Tidak dapat menulis file.")
                            output.use { stream ->
                                val buffer = ByteArray(64 * 1024)
                                while (true) {
                                    val read = zip.read(buffer)
                                    if (read < 0) break
                                    guard.addBytes(read)
                                    stream.write(buffer, 0, read)
                                }
                            }
                        } catch (error: Exception) {
                            outputFile.delete()
                            throw error
                        }
                    }
                    zip.closeEntry()
                }
            }
        }
    } catch (error: Exception) {
        destination.delete()
        throw error
    }
    return "Ekstraksi selesai: " + count + " item ke folder " + folderName + "."
}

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
    var clipboardEntry by remember { mutableStateOf<ShinClipboardEntry?>(null) }
    var pasting by remember { mutableStateOf(false) }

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

    val filePrefs = remember { context.getSharedPreferences("shinos_files", android.content.Context.MODE_PRIVATE) }
    var skin by remember { mutableIntStateOf(filePrefs.getInt("bg", 0).coerceIn(FileBackgrounds.indices)) }
    var skinMenu by remember { mutableStateOf(false) }

    FileSkinTheme(FileBackgrounds[skin].second) {
    Dialog(
        onDismissRequest = onClose,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        val window = (androidx.compose.ui.platform.LocalView.current.parent as? androidx.compose.ui.window.DialogWindowProvider)?.window
        androidx.compose.runtime.SideEffect { window?.setLayout(-1, -1) }
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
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
                            Box {
                                IconButton({ skinMenu = true }) { Icon(Icons.Default.Palette, contentDescription = "Ganti latar") }
                                DropdownMenu(skinMenu, { skinMenu = false }) {
                                    FileBackgrounds.forEachIndexed { i, (label, _) ->
                                        DropdownMenuItem(
                                            text = { Text(if (i == skin) "$label  ✓" else label) },
                                            onClick = { skin = i; skinMenu = false; filePrefs.edit().putInt("bg", i).apply() },
                                        )
                                    }
                                }
                            }
                            if (clipboardEntry != null) {
                                IconButton(
                                    onClick = {
                                        val pending = clipboardEntry ?: return@IconButton
                                        if (pending.move && pathNames == pending.sourcePath) {
                                            message = "Item sudah berada di folder ini."
                                        } else if (pending.isDirectory && pathNames.size > pending.sourcePath.size &&
                                            pathNames.take(pending.sourcePath.size) == pending.sourcePath &&
                                            pathNames[pending.sourcePath.size] == pending.name
                                        ) {
                                            message = "Folder tidak dapat ditempel ke dalam dirinya sendiri."
                                        } else {
                                            scope.launch {
                                                pasting = true
                                                val result = withContext(Dispatchers.IO) {
                                                    runCatching {
                                                        val sourceFolder = resolveShinFolder(context, pending.sourceTreeUri, pending.sourcePath)
                                                        val source = sourceFolder.findFile(pending.name) ?: error("File sumber tidak ditemukan.")
                                                        val destination = resolveShinFolder(context, Uri.parse(treeUriText), pathNames)
                                                        copyDocumentInto(context, source, destination, pending.name)
                                                        if (pending.move && !source.delete()) {
                                                            "Berhasil menyalin, tetapi sumber tidak dapat dihapus. Periksa kedua folder."
                                                        } else {
                                                            if (pending.move) "Item berhasil dipindahkan." else "Item berhasil disalin."
                                                        }
                                                    }
                                                }
                                                message = result.getOrElse { it.message ?: "Salin/pindah gagal." }
                                                if (result.isSuccess) clipboardEntry = null
                                                pasting = false
                                                refreshToken++
                                            }
                                        }
                                    },
                                    enabled = !pasting && treeUriText.isNotBlank(),
                                ) { Icon(Icons.Default.ContentPaste, contentDescription = "Tempel") }
                            }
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
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        shape = RoundedCornerShape(18.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(Modifier.padding(start = 16.dp, end = 8.dp, top = 8.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(
                                    if (treeUriText.isBlank()) "Belum ada folder" else (listOf("Folder pilihan") + pathNames).joinToString("  ›  "),
                                    style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    if (message.isNotBlank() && entries.isNotEmpty()) message
                                    else "${entries.count { it.isDirectory }} folder · ${entries.count { !it.isDirectory }} file",
                                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            TextButton(onClick = { folderPicker.launch(null) }) { Text("Pilih") }
                        }
                    }
                    if (pathNames.isNotEmpty()) {
                        TextButton(onClick = { pathNames = pathNames.dropLast(1) }) { Text("‹  ..  Folder induk") }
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
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            items(visibleEntries, key = { it.uri.toString() }) { entry ->
                                ListItem(
                                    colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.background),
                                    headlineContent = { Text(entry.name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                    supportingContent = {
                                        Text(
                                            if (entry.isDirectory) "Folder"
                                            else listOfNotNull(formatFileSize(entry.size), entry.mimeType).joinToString(" • "),
                                            maxLines = 1,
                                        )
                                    },
                                    leadingContent = { FileBadge(entry.name, entry.isDirectory) },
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
                                                    text = { Text("Salin") },
                                                    leadingIcon = { Icon(Icons.Default.ContentCopy, null) },
                                                    onClick = {
                                                        clipboardEntry = ShinClipboardEntry(entry.uri, entry.name, entry.isDirectory, entry.mimeType, pathNames, Uri.parse(treeUriText), move = false)
                                                        message = "${entry.name} siap disalin. Buka folder tujuan lalu tekan Tempel."
                                                        menuEntry = null
                                                    },
                                                )
                                                DropdownMenuItem(
                                                    text = { Text("Pindahkan") },
                                                    leadingIcon = { Icon(Icons.Default.ContentCut, null) },
                                                    onClick = {
                                                        clipboardEntry = ShinClipboardEntry(entry.uri, entry.name, entry.isDirectory, entry.mimeType, pathNames, Uri.parse(treeUriText), move = true)
                                                        message = "${entry.name} siap dipindahkan. Buka folder tujuan lalu tekan Tempel."
                                                        menuEntry = null
                                                    },
                                                )
                                                DropdownMenuItem(
                                                    text = { Text("Kompres ke ZIP") },
                                                    onClick = {
                                                        menuEntry = null
                                                        scope.launch {
                                                            pasting = true
                                                            val result = withContext(Dispatchers.IO) {
                                                                runCatching {
                                                                    val parent = resolveShinFolder(context, Uri.parse(treeUriText), pathNames)
                                                                    val source = parent.findFile(entry.name) ?: error("Item sumber tidak ditemukan.")
                                                                    createSafZip(context, parent, source)
                                                                }
                                                            }
                                                            message = result.getOrElse { it.message ?: "Gagal membuat ZIP." }
                                                            pasting = false
                                                            refreshToken++
                                                        }
                                                    },
                                                )
                                                if (!entry.isDirectory && entry.name.substringAfterLast('.', "").equals("zip", ignoreCase = true)) {
                                                    DropdownMenuItem(
                                                        text = { Text("Ekstrak ZIP") },
                                                        onClick = {
                                                            menuEntry = null
                                                            scope.launch {
                                                                pasting = true
                                                                val result = withContext(Dispatchers.IO) {
                                                                    runCatching {
                                                                        val parent = resolveShinFolder(context, Uri.parse(treeUriText), pathNames)
                                                                        val archive = parent.findFile(entry.name) ?: error("Arsip tidak ditemukan.")
                                                                        extractSafZip(context, parent, archive)
                                                                    }
                                                                }
                                                                message = result.getOrElse { it.message ?: "Gagal mengekstrak ZIP." }
                                                                pasting = false
                                                                refreshToken++
                                                            }
                                                        },
                                                    )
                                                }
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
                                    modifier = Modifier.clip(RoundedCornerShape(16.dp)).clickable {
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
                    if (pasting) LinearProgressIndicator(Modifier.fillMaxWidth())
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
