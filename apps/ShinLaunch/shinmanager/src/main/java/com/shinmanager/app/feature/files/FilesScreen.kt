package com.shinmanager.app.feature.files

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.webkit.MimeTypeMap
import android.os.Build
import android.provider.Settings
import android.text.format.Formatter
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.RequiresApi
import androidx.annotation.StringRes
import androidx.core.content.FileProvider
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.material3.ListItemDefaults
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCut
import androidx.compose.material.icons.filled.CreateNewFolder
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.DriveFileRenameOutline
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.InsertDriveFile
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.shinmanager.app.R
import com.shinmanager.app.feature.files.domain.AdvancedArchiveFormat
import com.shinmanager.app.feature.files.domain.ArchiveProblem
import com.shinmanager.app.feature.files.domain.ConflictPolicy
import com.shinmanager.app.feature.files.domain.FailureReason
import com.shinmanager.app.feature.files.domain.FileEntry
import com.shinmanager.app.feature.files.domain.FileKind
import com.shinmanager.app.feature.files.domain.ListFailure
import com.shinmanager.app.feature.files.domain.SortField
import com.shinmanager.app.feature.files.domain.SortSpec
import com.shinmanager.app.feature.files.domain.TrashItem
import java.io.File
import java.text.DateFormat
import java.util.Date

@Composable
fun FilesScreen(
    modifier: Modifier = Modifier,
    viewModel: FilesViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    var useSafBrowser by remember { mutableStateOf(true) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { viewModel.refreshAccess() }

    SkinnedFiles(modifier) {
    when {
        useSafBrowser -> SafBrowserScreen(
            onUseAdvancedManager = { useSafBrowser = false },
            modifier = Modifier,
        )
        state.hasAccess -> Column(Modifier.fillMaxSize()) {
            TextButton(onClick = { useSafBrowser = true }) { Text("Kembali ke mode SAF") }
            FilesContent(state = state, vm = viewModel, modifier = Modifier.weight(1f))
        }
        else -> Column(Modifier.fillMaxSize()) {
            TextButton(onClick = { useSafBrowser = true }) { Text("Gunakan mode SAF tanpa izin semua file") }
            StorageAccessPrompt(onChanged = viewModel::refreshAccess, modifier = Modifier.weight(1f))
        }
    }
    }
}

// ---------------------------------------------------------------- izin

/** Mengembalikan fungsi yang membuka halaman izin yang sesuai versi Android; [onResult] dipanggil setelah izin runtime dijawab. */
@Composable
internal fun rememberStorageAccessRequest(onResult: () -> Unit): () -> Unit {
    val context = LocalContext.current
    val launcher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions(),
    ) { onResult() }
    return remember(context, launcher) {
        {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                openAllFilesSettings(context)
            } else {
                launcher.launch(
                    arrayOf(
                        Manifest.permission.READ_EXTERNAL_STORAGE,
                        Manifest.permission.WRITE_EXTERNAL_STORAGE,
                    ),
                )
            }
        }
    }
}

@Composable
private fun StorageAccessPrompt(onChanged: () -> Unit, modifier: Modifier = Modifier) {
    val request = rememberStorageAccessRequest(onChanged)
    Column(
        modifier = modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(stringResource(R.string.files_perm_title), style = MaterialTheme.typography.headlineSmall)
        Text(stringResource(R.string.files_perm_body))
        Text(stringResource(R.string.files_perm_limits), style = MaterialTheme.typography.bodySmall)
        Button(onClick = request) { Text(stringResource(R.string.files_perm_enable)) }
        Text(stringResource(R.string.files_perm_limited_note), style = MaterialTheme.typography.bodySmall)
    }
}

/** Dialog yang muncul saat aplikasi dibuka bila akses semua file belum aktif. Aplikasi tetap bisa dipakai bila ditunda. */
@Composable
fun AllFilesAccessDialog(onChanged: () -> Unit, onDismiss: () -> Unit) {
    val request = rememberStorageAccessRequest(onChanged)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.files_perm_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(R.string.files_perm_body))
                Text(stringResource(R.string.files_perm_limits), style = MaterialTheme.typography.bodySmall)
            }
        },
        confirmButton = { TextButton(onClick = request) { Text(stringResource(R.string.files_perm_enable)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.perm_not_now)) } },
    )
}

@RequiresApi(Build.VERSION_CODES.R)
private fun openAllFilesSettings(context: Context) {
    val appIntent = Intent(
        Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
        Uri.parse("package:${context.packageName}"),
    )
    try {
        context.startActivity(appIntent)
    } catch (e: ActivityNotFoundException) {
        try {
            context.startActivity(Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION))
        } catch (e2: ActivityNotFoundException) {
            // Perangkat tanpa halaman ini: pengguna harus membukanya manual dari Settings.
        }
    }
}

// ---------------------------------------------------------------- konten

private sealed interface FilesDialog {
    data object NewFolder : FilesDialog
    data class Rename(val currentName: String) : FilesDialog
    data class Delete(val count: Int, val where: String) : FilesDialog
    data class Transfer(val move: Boolean, val destination: String) : FilesDialog
    data class Open(val entry: FileEntry) : FilesDialog
    data object CompressFormat : FilesDialog
    data object ExtractPassword : FilesDialog
    data object CreateEncryptedZip : FilesDialog
    data class HexEdit(val file: File) : FilesDialog
    data class ApkInfo(val file: File) : FilesDialog
}

@Composable
private fun FilesContent(state: FilesUiState, vm: FilesViewModel, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    var dialog by remember { mutableStateOf<FilesDialog?>(null) }
    var archivePassword by remember { mutableStateOf("") }
    var archivePasswordConfirm by remember { mutableStateOf("") }
    var hexOffset by remember { mutableStateOf("0") }
    var hexBytes by remember { mutableStateOf("") }
    val active = state.panes.getOrNull(state.activePane)
    val onOpenFile: (FileEntry) -> Unit = { entry -> dialog = FilesDialog.Open(entry) }
    val selectedCount = active?.selection?.size ?: 0
    val selectedEntries = active?.entries?.filter { it.path in active.selection }.orEmpty()
    val canExtract = selectedEntries.singleOrNull()?.let { entry ->
        !entry.isDirectory && (
            entry.extension.lowercase() in setOf("zip", "jar", "apk", "7z", "rar", "tar", "tgz") ||
                entry.name.endsWith(".tar.gz", ignoreCase = true)
            )
    } == true
    val canOpenInTab = selectedEntries.singleOrNull()?.isDirectory == true

    BackHandler(enabled = state.viewer != null || state.tools != null || state.trash != null) {
        when {
            state.viewer != null -> vm.requestCloseViewer()
            state.tools != null -> vm.closeTools()
            else -> vm.closeTrash()
        }
    }

    val viewer = state.viewer
    if (viewer != null) ViewerScreen(viewer, vm, modifier) else Column(modifier.fillMaxSize()) {
        TopControls(state, vm)
        if (state.busy) LinearProgressIndicator(Modifier.fillMaxWidth())
        state.message?.let {
            MessageBanner(
                message = it,
                onDismiss = vm::dismissMessage,
                onUndo = { ids -> vm.dismissMessage(); vm.undoTrash(ids) },
                onUndoRename = { applied -> vm.dismissMessage(); vm.undoRename(applied) },
                onInstall = { path ->
                    if (!openWithOtherApp(context, File(path))) vm.postMessage(UiMessage(R.string.msg_cannot_open))
                },
                onInstallSet = { path ->
                    if (!ApkSetInstaller.install(context, File(path))) {
                        vm.postMessage(UiMessage(R.string.clone_install_start_failed))
                    }
                },
            )
        }

        val trash = state.trash
        val tools = state.tools
        if (trash != null) {
            TrashPanel(trash, vm, Modifier.weight(1f).fillMaxWidth())
        } else if (tools != null) {
            ToolsScreen(tools, vm, Modifier.weight(1f).fillMaxWidth())
        } else BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
            val wide = maxWidth >= 600.dp
            when {
                state.dualPane && wide -> Row(Modifier.fillMaxSize()) {
                    FilePane(0, state, vm, onOpenFile, Modifier.weight(1f).fillMaxSize())
                    FilePane(1, state, vm, onOpenFile, Modifier.weight(1f).fillMaxSize())
                }
                state.dualPane -> Column(Modifier.fillMaxSize()) {
                    FilePane(0, state, vm, onOpenFile, Modifier.weight(1f).fillMaxWidth())
                    FilePane(1, state, vm, onOpenFile, Modifier.weight(1f).fillMaxWidth())
                }
                else -> FilePane(0, state, vm, onOpenFile, Modifier.fillMaxSize())
            }
        }

        if (trash == null && tools == null) ActionBar(
            selectedCount = selectedCount,
            dual = state.dualPane,
            onNewFolder = { dialog = FilesDialog.NewFolder },
            onRename = {
                val entry = active?.entries?.firstOrNull { it.path in active.selection }
                if (entry != null) dialog = FilesDialog.Rename(entry.name)
            },
            onTrash = vm::trashSelected,
            onDeletePermanently = { dialog = FilesDialog.Delete(selectedCount, active?.path?.absolutePath.orEmpty()) },
            onCopy = {
                val dest = state.panes.getOrNull(1 - state.activePane)?.path?.absolutePath.orEmpty()
                dialog = FilesDialog.Transfer(move = false, destination = dest)
            },
            onMove = {
                val dest = state.panes.getOrNull(1 - state.activePane)?.path?.absolutePath.orEmpty()
                dialog = FilesDialog.Transfer(move = true, destination = dest)
            },
            onSelectAll = vm::selectAll,
            onInvert = vm::invertSelection,
            onClear = vm::clearSelection,
            onProperties = vm::showProperties,
            canExtract = canExtract,
            canOpenInTab = canOpenInTab,
            onCompress = vm::compressSelected,
            onAdvancedCompress = { dialog = FilesDialog.CompressFormat },
            onBackupSelected = vm::backupSelectedFiles,
            onSignApkSet = vm::signSelectedApkSet,
            canSignApkSet = selectedEntries.size > 1 && selectedEntries.all {
                !it.isDirectory && it.extension.equals("apk", ignoreCase = true)
            },
            onExtract = { dialog = FilesDialog.ExtractPassword },
            onOpenInTab = vm::openSelectedFolderInNewTab,
            onBatchRename = vm::openBatchRename,
            canCloneApk = selectedEntries.isNotEmpty() && selectedEntries.all { !it.isDirectory && it.extension.equals("apk", ignoreCase = true) },
            onCloneApk = vm::openCloneForSelectedApk,
        )
    }

    state.rename?.let { BatchRenameDialog(it, vm) }
    state.clone?.let { CloneDialog(it, vm) }
    state.apkEdit?.let { ApkManifestEditDialog(it, vm) }
    state.apkInfo?.let { ApkInfoDialog(it, vm) }
    state.fileHashes?.let { FileHashDialog(it, vm) }

    state.properties?.let { props ->
        PropertiesDialog(props, onCompute = vm::computeChecksums, onDismiss = vm::closeProperties)
    }

    when (val d = dialog) {
        null -> Unit
        FilesDialog.NewFolder -> NameDialog(
            title = R.string.dialog_new_folder_title,
            initial = "",
            onConfirm = { vm.createFolder(it); dialog = null },
            onDismiss = { dialog = null },
        )
        is FilesDialog.Rename -> NameDialog(
            title = R.string.dialog_rename_title,
            initial = d.currentName,
            onConfirm = { vm.renameSelected(it); dialog = null },
            onDismiss = { dialog = null },
        )
        is FilesDialog.Delete -> AlertDialog(
            onDismissRequest = { dialog = null },
            title = { Text(stringResource(R.string.dialog_delete_title)) },
            text = {
                Surface(color = MaterialTheme.colorScheme.errorContainer, shape = RoundedCornerShape(14.dp)) {
                    Text(
                        stringResource(R.string.dialog_delete_body, d.count, d.where),
                        modifier = Modifier.padding(12.dp),
                        color = MaterialTheme.colorScheme.onErrorContainer,
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = { vm.deleteSelected(); dialog = null }) {
                    Text(stringResource(R.string.action_delete_permanently))
                }
            },
            dismissButton = {
                TextButton(onClick = { dialog = null }) { Text(stringResource(R.string.action_cancel)) }
            },
        )
        is FilesDialog.Open -> OpenDialog(
            entry = d.entry,
            onManifestEdit = {
                dialog = null
                vm.openApkManifestEditor(d.entry.file)
            },
            onHexEdit = {
                dialog = null
                hexOffset = "0"
                hexBytes = ""
                dialog = FilesDialog.HexEdit(d.entry.file)
            },
            onApkInfo = {
                dialog = null
                vm.openApkInfo(d.entry.file)
            },
            onSignApk = {
                dialog = null
                vm.signApk(d.entry.file)
            },
            onFileHashes = {
                dialog = null
                vm.openFileHashes(d.entry.file)
            },
            onOtherApp = {
                dialog = null
                if (!openWithOtherApp(context, d.entry.file)) vm.postMessage(UiMessage(R.string.msg_cannot_open))
            },
            onViewer = { kind -> dialog = null; vm.openViewer(kind, d.entry.file) },
            onDismiss = { dialog = null },
        )
        FilesDialog.CreateEncryptedZip -> AlertDialog(
            onDismissRequest = { archivePassword = ""; archivePasswordConfirm = ""; dialog = null },
            title = { Text(stringResource(R.string.archive_encrypted_zip_title)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = archivePassword,
                        onValueChange = { archivePassword = it },
                        label = { Text(stringResource(R.string.archive_password_hint)) },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp),
                    )
                    OutlinedTextField(
                        value = archivePasswordConfirm,
                        onValueChange = { archivePasswordConfirm = it },
                        label = { Text(stringResource(R.string.archive_password_confirm)) },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp),
                    )
                    Surface(color = MaterialTheme.colorScheme.secondaryContainer, shape = RoundedCornerShape(12.dp)) {
                        Text(
                            stringResource(R.string.archive_encrypted_zip_note),
                            modifier = Modifier.padding(12.dp),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(
                    enabled = archivePassword.length >= 8 && archivePassword == archivePasswordConfirm,
                    onClick = {
                        val password = archivePassword.toCharArray()
                        archivePassword = ""
                        archivePasswordConfirm = ""
                        dialog = null
                        vm.compressSelectedEncryptedZip(password)
                    },
                ) { Text(stringResource(R.string.action_compress)) }
            },
            dismissButton = {
                TextButton(onClick = { archivePassword = ""; archivePasswordConfirm = ""; dialog = null }) {
                    Text(stringResource(R.string.action_cancel))
                }
            },
        )
        is FilesDialog.ApkInfo -> {
            vm.openApkInfo(d.file)
            dialog = null
        }
        is FilesDialog.HexEdit -> AlertDialog(
            onDismissRequest = { dialog = null },
            title = { Text(stringResource(R.string.hex_edit_title)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(d.file.name, style = MaterialTheme.typography.bodySmall)
                    OutlinedTextField(
                        value = hexOffset,
                        onValueChange = { hexOffset = it },
                        label = { Text(stringResource(R.string.hex_edit_offset)) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp),
                    )
                    OutlinedTextField(
                        value = hexBytes,
                        onValueChange = { hexBytes = it },
                        label = { Text(stringResource(R.string.hex_edit_bytes)) },
                        modifier = Modifier.fillMaxWidth(),
                        minLines = 2,
                        shape = RoundedCornerShape(14.dp),
                    )
                    Surface(color = MaterialTheme.colorScheme.tertiaryContainer, shape = RoundedCornerShape(12.dp)) {
                        Text(
                            stringResource(R.string.hex_edit_warning),
                            modifier = Modifier.padding(12.dp),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onTertiaryContainer,
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    vm.patchHex(d.file, hexOffset.toLongOrNull() ?: -1L, hexBytes)
                    dialog = null
                }) { Text(stringResource(R.string.text_save)) }
            },
            dismissButton = {
                TextButton(onClick = { dialog = null }) { Text(stringResource(R.string.action_cancel)) }
            },
        )
        FilesDialog.ExtractPassword -> AlertDialog(
            onDismissRequest = { archivePassword = ""; dialog = null },
            title = { Text(stringResource(R.string.archive_password_title)) },
            text = {
                Column {
                    Text(stringResource(R.string.archive_password_optional), style = MaterialTheme.typography.bodySmall)
                    OutlinedTextField(
                        value = archivePassword,
                        onValueChange = { archivePassword = it },
                        label = { Text(stringResource(R.string.archive_password_hint)) },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    val password = archivePassword.takeIf { it.isNotEmpty() }?.toCharArray()
                    archivePassword = ""
                    dialog = null
                    vm.extractSelected(password)
                }) { Text(stringResource(R.string.action_extract)) }
            },
            dismissButton = {
                TextButton(onClick = { archivePassword = ""; dialog = null }) {
                    Text(stringResource(R.string.action_cancel))
                }
            },
        )
        FilesDialog.CompressFormat -> AlertDialog(
            onDismissRequest = { dialog = null },
            title = { Text(stringResource(R.string.archive_format_title)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Surface(color = MaterialTheme.colorScheme.surfaceContainerLow, shape = RoundedCornerShape(12.dp)) {
                        TextButton(
                            onClick = { vm.compressSelectedAdvanced(AdvancedArchiveFormat.TAR); dialog = null },
                            modifier = Modifier.fillMaxWidth(),
                        ) { Text(stringResource(R.string.archive_format_tar)) }
                    }
                    Surface(color = MaterialTheme.colorScheme.surfaceContainerLow, shape = RoundedCornerShape(12.dp)) {
                        TextButton(
                            onClick = { vm.compressSelectedAdvanced(AdvancedArchiveFormat.TAR_GZ); dialog = null },
                            modifier = Modifier.fillMaxWidth(),
                        ) { Text(stringResource(R.string.archive_format_targz)) }
                    }
                    Surface(color = MaterialTheme.colorScheme.surfaceContainerLow, shape = RoundedCornerShape(12.dp)) {
                        TextButton(
                            onClick = { vm.compressSelectedAdvanced(AdvancedArchiveFormat.SEVEN_ZIP); dialog = null },
                            modifier = Modifier.fillMaxWidth(),
                        ) { Text(stringResource(R.string.archive_format_7z)) }
                    }
                    Surface(color = MaterialTheme.colorScheme.secondaryContainer, shape = RoundedCornerShape(12.dp)) {
                        TextButton(
                            onClick = { archivePassword = ""; archivePasswordConfirm = ""; dialog = FilesDialog.CreateEncryptedZip },
                            modifier = Modifier.fillMaxWidth(),
                        ) { Text(stringResource(R.string.archive_format_encrypted_zip), color = MaterialTheme.colorScheme.onSecondaryContainer) }
                    }
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(onClick = { dialog = null }) { Text(stringResource(R.string.action_cancel)) }
            },
        )
        is FilesDialog.Transfer -> TransferDialog(
            move = d.move,
            destination = d.destination,
            onConfirm = { policy -> vm.transferSelected(d.move, policy); dialog = null },
            onDismiss = { dialog = null },
        )
    }
}

@Composable
private fun FilePane(
    index: Int,
    state: FilesUiState,
    vm: FilesViewModel,
    onOpenFile: (FileEntry) -> Unit,
    modifier: Modifier,
) {
    val pane = state.panes.getOrNull(index) ?: return
    val isActive = state.dualPane && state.activePane == index
    val borderColor = if (isActive) MaterialTheme.colorScheme.primary else Color.Transparent

    Column(modifier.border(2.dp, borderColor)) {
        LocationBar(
            path = pane.path.absolutePath,
            rootPath = state.rootPath,
            onActivate = { vm.setActive(index) },
            onUp = { vm.navigateUp(index) },
            onOpen = { vm.openDirectory(index, File(it)) },
        )
        TabStrip(index, pane, vm)
        when {
            pane.loading && pane.entries.isEmpty() ->
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
            pane.error != null ->
                Text(stringResource(listErrorRes(pane.error)), Modifier.padding(16.dp))
            pane.entries.isEmpty() ->
                Column(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Icon(
                        Icons.Filled.FolderOpen,
                        contentDescription = null,
                        modifier = Modifier.size(56.dp),
                        tint = MaterialTheme.colorScheme.outline,
                    )
                    Text(stringResource(R.string.files_empty), Modifier.padding(8.dp))
                }
            else -> LazyColumn(Modifier.fillMaxSize()) {
                items(pane.entries, key = { it.path }) { entry ->
                    EntryRow(
                        entry = entry,
                        selected = entry.path in pane.selection,
                        onOpen = {
                            if (entry.isDirectory) vm.openDirectory(index, entry.file)
                            else onOpenFile(entry)
                        },
                        onToggle = { vm.toggleSelect(index, entry.path) },
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun EntryRow(entry: FileEntry, selected: Boolean, onOpen: () -> Unit, onToggle: () -> Unit) {
    val context = LocalContext.current
    val subtitle = remember(entry.path, entry.size, entry.lastModified) {
        val date = DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT)
            .format(Date(entry.lastModified))
        if (entry.isDirectory) date else "${Formatter.formatShortFileSize(context, entry.size)} · $date"
    }
    ListItem(
        modifier = Modifier.combinedClickable(onClick = onOpen, onLongClick = onToggle),
        colors = ListItemDefaults.colors(
            containerColor = if (selected) MaterialTheme.colorScheme.secondaryContainer else Color.Transparent,
        ),
        leadingContent = { FileIcon(entry) },
        headlineContent = { Text(entry.name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
        supportingContent = { Text(subtitle) },
        trailingContent = {
            Checkbox(
                checked = selected,
                onCheckedChange = { onToggle() },
                modifier = Modifier.semantics { contentDescription = entry.name },
            )
        },
    )
}

@Composable
private fun MessageBanner(
    message: UiMessage,
    onDismiss: () -> Unit,
    onUndo: (List<String>) -> Unit,
    onUndoRename: (List<com.shinmanager.app.feature.files.domain.AppliedRename>) -> Unit,
    onInstall: (String) -> Unit,
    onInstallSet: (String) -> Unit,
) {
    val base = stringResource(message.textRes, *message.args.toTypedArray())
    val detail = message.detail?.let { stringResource(reasonRes(it)) }
        ?: message.archiveProblem?.let { stringResource(archiveProblemRes(it)) }
        ?: message.cloneProblem?.let { stringResource(cloneProblemRes(it)) }
    Card(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp), shape = RoundedCornerShape(18.dp), border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f)), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.72f))) {
        Row(Modifier.padding(start = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(if (detail != null) "$base $detail" else base, Modifier.weight(1f))
            if (message.undoIds.isNotEmpty()) {
                TextButton(onClick = { onUndo(message.undoIds) }) { Text(stringResource(R.string.action_undo)) }
            }
            message.installPath?.let { path ->
                TextButton(onClick = { onInstall(path) }) { Text(stringResource(R.string.action_install)) }
            }
            message.installSetDirectory?.let { path ->
                TextButton(onClick = { onInstallSet(path) }) { Text(stringResource(R.string.action_install_set)) }
            }
            if (message.undoRenames.isNotEmpty()) {
                TextButton(onClick = { onUndoRename(message.undoRenames) }) { Text(stringResource(R.string.action_undo)) }
            }
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_dismiss)) }
        }
    }
}

// ---------------------------------------------------------------- dialog

@Composable
private fun NameDialog(
    @StringRes title: Int,
    initial: String,
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    var text by remember { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(title)) },
        text = {
            OutlinedTextField(
                value = text,
                onValueChange = { text = it },
                singleLine = true,
                label = { Text(stringResource(R.string.dialog_name_label)) },
                shape = RoundedCornerShape(14.dp),
            )
        },
        confirmButton = { TextButton(onClick = { onConfirm(text) }) { Text(stringResource(R.string.action_ok)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) } },
    )
}

@Composable
private fun TransferDialog(
    move: Boolean,
    destination: String,
    onConfirm: (ConflictPolicy) -> Unit,
    onDismiss: () -> Unit,
) {
    var policy by remember { mutableStateOf(ConflictPolicy.KEEP_BOTH) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            val titleRes = if (move) R.string.dialog_move_title else R.string.dialog_copy_title
            Text(stringResource(titleRes, destination))
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Surface(color = MaterialTheme.colorScheme.surfaceContainer, shape = RoundedCornerShape(12.dp)) {
                    Text(stringResource(R.string.dialog_conflict_label), modifier = Modifier.fillMaxWidth().padding(12.dp), style = MaterialTheme.typography.titleSmall)
                }
                Surface(color = MaterialTheme.colorScheme.surfaceContainerLow, shape = RoundedCornerShape(12.dp)) {
                    Column(Modifier.fillMaxWidth().padding(horizontal = 10.dp)) {
                        PolicyOption(R.string.conflict_keep_both, policy == ConflictPolicy.KEEP_BOTH) {
                            policy = ConflictPolicy.KEEP_BOTH
                        }
                        PolicyOption(R.string.conflict_skip, policy == ConflictPolicy.SKIP) {
                            policy = ConflictPolicy.SKIP
                        }
                    }
                }
                Text(stringResource(R.string.conflict_note), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        },
        confirmButton = { TextButton(onClick = { onConfirm(policy) }) { Text(stringResource(R.string.action_ok)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) } },
    )
}

@Composable
private fun PolicyOption(@StringRes label: Int, selected: Boolean, onSelect: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .selectable(selected = selected, onClick = onSelect, role = Role.RadioButton)
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RadioButton(selected = selected, onClick = null)
        Text(stringResource(label), Modifier.padding(start = 12.dp))
    }
}

// ---------------------------------------------------------------- buka

/** Pemilih "Buka": urutan pilihan mengikuti jenis file; tidak ada yang dieksekusi oleh ShinManager. */
@Composable
private fun OpenDialog(
    entry: FileEntry,
    onManifestEdit: () -> Unit,
    onHexEdit: () -> Unit,
    onApkInfo: () -> Unit,
    onSignApk: () -> Unit,
    onFileHashes: () -> Unit,
    onOtherApp: () -> Unit,
    onViewer: (ViewerKind) -> Unit,
    onDismiss: () -> Unit,
) {
    val kind = FileKind.of(entry.name)
    val options = buildList<Pair<Int, () -> Unit>> {
        when (kind) {
            FileKind.IMAGE -> {
                add(R.string.open_image to { onViewer(ViewerKind.IMAGE) })
                add(R.string.open_with_app to onOtherApp)
                add(R.string.open_hex to { onViewer(ViewerKind.HEX) })
            }
            FileKind.TEXT -> {
                add(R.string.open_text to { onViewer(ViewerKind.TEXT) })
                add(R.string.open_with_app to onOtherApp)
                add(R.string.open_hex to { onViewer(ViewerKind.HEX) })
            }
            FileKind.ARCHIVE -> {
                if (entry.extension.equals("apk", ignoreCase = true)) {
                    add(R.string.action_edit_apk_manifest to onManifestEdit)
                }
                add(R.string.open_with_app to onOtherApp)
                add(R.string.open_hex to { onViewer(ViewerKind.HEX) })
            }
            FileKind.PDF -> {
                add(R.string.open_pdf to { onViewer(ViewerKind.PDF) })
                add(R.string.open_with_app to onOtherApp)
                add(R.string.open_hex to { onViewer(ViewerKind.HEX) })
            }
            FileKind.AUDIO -> {
                add(R.string.open_audio to { onViewer(ViewerKind.AUDIO) })
                add(R.string.open_with_app to onOtherApp)
            }
            FileKind.VIDEO -> {
                add(R.string.open_video to { onViewer(ViewerKind.VIDEO) })
                add(R.string.open_with_app to onOtherApp)
            }
            FileKind.DATABASE -> {
                add(R.string.open_database to { onViewer(ViewerKind.DATABASE) })
                add(R.string.open_with_app to onOtherApp)
            }
            FileKind.DEX -> {
                add(R.string.open_dex to { onViewer(ViewerKind.DEX) })
                add(R.string.open_with_app to onOtherApp)
            }
            FileKind.OTHER -> {
                add(R.string.open_with_app to onOtherApp)
                add(R.string.open_text to { onViewer(ViewerKind.TEXT) })
                add(R.string.open_hex to { onViewer(ViewerKind.HEX) })
            }
        }
        if (entry.extension.equals("apk", ignoreCase = true)) {
            add(R.string.action_apk_info to onApkInfo)
            add(R.string.action_sign_apk to onSignApk)
        }
        add(R.string.action_file_hashes to onFileHashes)
        add(R.string.edit_hex to onHexEdit)
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(entry.name, maxLines = 2, overflow = TextOverflow.Ellipsis) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    entry.file.absolutePath,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                options.forEach { (label, action) ->
                    Surface(color = MaterialTheme.colorScheme.surfaceContainerLow, shape = RoundedCornerShape(12.dp)) {
                        TextButton(onClick = action, modifier = Modifier.fillMaxWidth()) {
                            Text(stringResource(label), Modifier.fillMaxWidth())
                        }
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) } },
    )
}

// ---------------------------------------------------------------- tab

@Composable
private fun TabStrip(index: Int, pane: PaneState, vm: FilesViewModel) {
    val multiple = pane.tabs.paths.size > 1
    Row(
        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        pane.tabs.paths.forEachIndexed { i, path ->
            val selected = i == pane.tabs.active
            val label = path.trimEnd('/').substringAfterLast('/').ifEmpty { "/" }
            val container = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant
            Row(
                modifier = Modifier
                    .padding(end = 4.dp)
                    .background(container, RoundedCornerShape(16.dp))
                    .clickable { vm.selectTab(index, i) }
                    .padding(start = 12.dp, end = if (multiple) 2.dp else 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(label, maxLines = 1, style = MaterialTheme.typography.labelLarge)
                if (multiple) {
                    IconButton(onClick = { vm.closeTab(index, i) }, modifier = Modifier.size(32.dp)) {
                        Icon(
                            Icons.Filled.Close,
                            contentDescription = stringResource(R.string.tab_close),
                            modifier = Modifier.size(16.dp),
                        )
                    }
                }
            }
        }
        IconButton(onClick = { vm.openNewTab(index) }) {
            Icon(Icons.Filled.Add, contentDescription = stringResource(R.string.tab_new))
        }
        if (pane.tabs.closed.isNotEmpty()) {
            IconButton(onClick = { vm.reopenClosedTab(index) }) {
                Icon(Icons.Filled.Restore, contentDescription = stringResource(R.string.tab_reopen))
            }
        }
    }
}

// ---------------------------------------------------------------- sampah

@Composable
private fun TrashPanel(trash: TrashUiState, vm: FilesViewModel, modifier: Modifier = Modifier) {
    var confirmEmpty by remember { mutableStateOf(false) }
    Column(modifier) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                stringResource(R.string.trash_title),
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.weight(1f),
            )
            TextButton(enabled = trash.items.isNotEmpty(), onClick = { confirmEmpty = true }) {
                Text(stringResource(R.string.trash_empty_action))
            }
            TextButton(onClick = vm::closeTrash) { Text(stringResource(R.string.action_close)) }
        }
        Surface(color = MaterialTheme.colorScheme.surfaceContainerLow, shape = RoundedCornerShape(12.dp), modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)) {
            Text(
                stringResource(R.string.trash_note),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(12.dp),
            )
        }
        when {
            trash.loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
            trash.items.isEmpty() -> Surface(
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier.fillMaxWidth().padding(16.dp),
            ) {
                Text(stringResource(R.string.trash_empty), Modifier.padding(20.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            else -> LazyColumn(Modifier.fillMaxSize()) {
                items(trash.items, key = { it.id }) { item ->
                    TrashRow(
                        item = item,
                        onRestore = { vm.restoreFromTrash(listOf(item.id)) },
                        onPurge = { vm.purgeFromTrash(listOf(item.id)) },
                    )
                }
            }
        }
    }
    if (confirmEmpty) {
        AlertDialog(
            onDismissRequest = { confirmEmpty = false },
            title = { Text(stringResource(R.string.trash_empty_confirm_title)) },
            text = { Text(stringResource(R.string.trash_empty_confirm_body)) },
            confirmButton = {
                TextButton(onClick = { vm.emptyTrash(); confirmEmpty = false }) {
                    Text(stringResource(R.string.trash_empty_action))
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmEmpty = false }) { Text(stringResource(R.string.action_cancel)) }
            },
        )
    }
}

@Composable
private fun TrashRow(item: TrashItem, onRestore: () -> Unit, onPurge: () -> Unit) {
    val context = LocalContext.current
    val date = DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(item.deletedAt))
    Card(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 3.dp),
        shape = RoundedCornerShape(14.dp),
        colors = androidx.compose.material3.CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.68f)),
    ) {
        ListItem(
            leadingContent = {
                Icon(
                    imageVector = if (item.isDirectory) Icons.Filled.Folder else Icons.Filled.InsertDriveFile,
                    contentDescription = null,
                )
            },
            headlineContent = { Text(item.name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
            supportingContent = {
                Text(
                    "${item.originalPath} · ${Formatter.formatShortFileSize(context, item.sizeBytes)} · $date",
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            },
            trailingContent = {
                Row {
                    IconButton(onClick = onRestore) {
                        Icon(Icons.Filled.Restore, contentDescription = stringResource(R.string.trash_restore))
                    }
                    IconButton(onClick = onPurge) {
                        Icon(Icons.Filled.DeleteForever, contentDescription = stringResource(R.string.trash_purge))
                    }
                }
            },
        )
    }
}

// ---------------------------------------------------------------- buka file, properti

/** "Buka dengan": menyerahkan satu file ke aplikasi pilihan pengguna. ShinManager tidak mengeksekusi apa pun. */
private fun openWithOtherApp(context: Context, file: File): Boolean = try {
    val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
    val mime = MimeTypeMap.getSingleton().getMimeTypeFromExtension(file.extension.lowercase()) ?: "*/*"
    val view = Intent(Intent.ACTION_VIEW)
        .setDataAndType(uri, mime)
        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    // APK langsung ke pemasang sistem (tanpa pemilih aplikasi lain); file lain lewat pemilih.
    val intent = if (file.extension.equals("apk", ignoreCase = true)) {
        view
    } else {
        Intent.createChooser(view, null).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    context.startActivity(intent)
    true
} catch (e: ActivityNotFoundException) {
    false
} catch (e: IllegalArgumentException) {
    false // lokasi di luar penyimpanan bersama internal (mis. SD card) belum bisa dibagikan
}

@Composable
private fun PropertiesDialog(state: PropertiesState, onCompute: () -> Unit, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val entry = state.entry
    val file = entry.file
    val yes = stringResource(R.string.value_yes)
    val no = stringResource(R.string.value_no)
    val mime = if (entry.isDirectory) null else MimeTypeMap.getSingleton().getMimeTypeFromExtension(entry.extension)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.prop_title)) },
        text = {
            Column(
                Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Surface(color = MaterialTheme.colorScheme.surfaceContainer, shape = RoundedCornerShape(14.dp)) {
                    Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Text(if (entry.isDirectory) "FOLDER" else "FILE", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                        Text(entry.name, style = MaterialTheme.typography.titleSmall)
                    }
                }
                PropRow(R.string.prop_name, entry.name)
                PropRow(R.string.prop_location, file.parent.orEmpty())
                PropRow(
                    R.string.prop_kind,
                    if (entry.isDirectory) stringResource(R.string.prop_kind_folder) else mime ?: entry.extension.ifEmpty { "-" },
                )
                if (entry.isDirectory) {
                    val stats = state.stats
                    PropRow(
                        R.string.prop_contents,
                        when {
                            stats != null -> stringResource(
                                R.string.prop_contents_value,
                                stats.files,
                                stats.folders,
                                Formatter.formatFileSize(context, stats.totalBytes),
                            )
                            state.statsFailed -> stringResource(R.string.prop_failed)
                            else -> stringResource(R.string.prop_calculating)
                        },
                    )
                } else {
                    PropRow(R.string.prop_size, "${Formatter.formatFileSize(context, entry.size)} (${entry.size} B)")
                }
                PropRow(
                    R.string.prop_modified,
                    DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.MEDIUM).format(Date(entry.lastModified)),
                )
                PropRow(
                    R.string.prop_access,
                    stringResource(R.string.prop_access_value, if (file.canRead()) yes else no, if (file.canWrite()) yes else no),
                )
                if (!entry.isDirectory) {
                    Surface(color = MaterialTheme.colorScheme.surfaceContainerLow, shape = RoundedCornerShape(14.dp)) {
                        Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(stringResource(R.string.prop_checksums), style = MaterialTheme.typography.titleSmall)
                            when {
                                state.computing -> Row(verticalAlignment = Alignment.CenterVertically) {
                                    CircularProgressIndicator(Modifier.padding(end = 12.dp))
                                    Text(stringResource(R.string.prop_calculating))
                                }
                                state.checksums != null -> SelectionContainer {
                                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                        state.checksums.forEach { (algorithm, value) ->
                                            Text(
                                                text = "${algorithm.label}: $value",
                                                style = MaterialTheme.typography.bodySmall,
                                                fontFamily = FontFamily.Monospace,
                                            )
                                        }
                                    }
                                }
                                else -> {
                                    if (state.checksumsFailed) Text(stringResource(R.string.prop_failed), color = MaterialTheme.colorScheme.error)
                                    Button(onClick = onCompute) { Text(stringResource(R.string.prop_compute)) }
                                }
                            }
                            Text(stringResource(R.string.prop_checksum_note), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_close)) } },
    )
}

@Composable
private fun PropRow(@StringRes label: Int, value: String) {
    Surface(color = MaterialTheme.colorScheme.surfaceContainerLow, shape = RoundedCornerShape(10.dp)) {
        Column(
            Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(stringResource(label), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(value, style = MaterialTheme.typography.bodyMedium)
        }
    }
}

// ---------------------------------------------------------------- pemetaan string

@StringRes
internal fun sortLabel(field: SortField): Int = when (field) {
    SortField.NAME -> R.string.sort_name
    SortField.SIZE -> R.string.sort_size
    SortField.DATE -> R.string.sort_date
    SortField.TYPE -> R.string.sort_type
}

@StringRes
private fun listErrorRes(failure: ListFailure): Int = when (failure) {
    ListFailure.NOT_FOUND -> R.string.list_not_found
    ListFailure.NOT_A_DIRECTORY -> R.string.list_not_dir
    ListFailure.ACCESS_DENIED -> R.string.list_denied
}

@StringRes
private fun archiveProblemRes(problem: ArchiveProblem): Int = when (problem) {
    ArchiveProblem.UNSAFE_PATH -> R.string.archive_unsafe
    ArchiveProblem.ENCRYPTED -> R.string.archive_encrypted
    ArchiveProblem.CORRUPT -> R.string.archive_corrupt
    ArchiveProblem.IO_ERROR -> R.string.archive_io
    ArchiveProblem.TOO_MANY_ENTRIES -> R.string.archive_too_many
    ArchiveProblem.TOO_LARGE -> R.string.archive_too_large
    ArchiveProblem.NO_SPACE -> R.string.archive_no_space
    ArchiveProblem.CANCELLED -> R.string.archive_cancelled
    ArchiveProblem.DESTINATION_NOT_EMPTY -> R.string.archive_dest
    ArchiveProblem.SYMLINK_SKIPPED -> R.string.archive_symlink
}

@StringRes
private fun cloneProblemRes(problem: com.shinmanager.app.feature.files.domain.CloneProblem): Int = when (problem) {
    com.shinmanager.app.feature.files.domain.CloneProblem.NOT_AN_APK -> R.string.clone_not_apk
    com.shinmanager.app.feature.files.domain.CloneProblem.NO_MANIFEST -> R.string.clone_p_no_manifest
    com.shinmanager.app.feature.files.domain.CloneProblem.MALFORMED_MANIFEST -> R.string.clone_p_malformed
    com.shinmanager.app.feature.files.domain.CloneProblem.SPLIT_APK -> R.string.clone_p_split
    com.shinmanager.app.feature.files.domain.CloneProblem.INVALID_PACKAGE -> R.string.clone_p_invalid
    com.shinmanager.app.feature.files.domain.CloneProblem.SAME_PACKAGE -> R.string.clone_p_same
    com.shinmanager.app.feature.files.domain.CloneProblem.IO_ERROR -> R.string.clone_p_io
    com.shinmanager.app.feature.files.domain.CloneProblem.SIGN_FAILED -> R.string.clone_p_sign
    com.shinmanager.app.feature.files.domain.CloneProblem.MANIFEST_TOO_LARGE -> R.string.clone_p_manifest_too_large
}

@StringRes
private fun reasonRes(reason: FailureReason): Int = when (reason) {
    FailureReason.INVALID_NAME -> R.string.reason_invalid_name
    FailureReason.ALREADY_EXISTS -> R.string.reason_exists
    FailureReason.INTO_ITSELF -> R.string.reason_into_itself
    FailureReason.NOT_FOUND -> R.string.reason_not_found
    FailureReason.IO_ERROR -> R.string.reason_io
    FailureReason.VERIFY_FAILED -> R.string.reason_verify
    FailureReason.SYMLINK_UNSUPPORTED -> R.string.reason_symlink
    FailureReason.TOO_MANY_ITEMS -> R.string.reason_too_many_items
    FailureReason.TOO_DEEP -> R.string.reason_too_deep
}
