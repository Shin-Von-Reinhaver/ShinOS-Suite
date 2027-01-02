package com.shinmanager.app.feature.files

import androidx.annotation.StringRes
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.Sort
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Bookmarks
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ContentCut
import androidx.compose.material.icons.filled.CreateNewFolder
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DriveFileRenameOutline
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.SelectAll
import androidx.compose.material.icons.filled.VerticalSplit
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.shinmanager.app.R
import com.shinmanager.app.feature.files.domain.Breadcrumbs
import com.shinmanager.app.feature.files.domain.SortField
import com.shinmanager.app.feature.files.domain.SortSpec

@Composable
internal fun TopControls(state: FilesUiState, vm: FilesViewModel) {
    var sortMenu by remember { mutableStateOf(false) }
    var bookmarkMenu by remember { mutableStateOf(false) }
    var moreMenu by remember { mutableStateOf(false) }
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.End,
    ) {
        IconButton(onClick = { vm.toggleDual() }) {
            Icon(
                Icons.Filled.VerticalSplit,
                contentDescription = stringResource(R.string.files_dual),
                tint = if (state.dualPane) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Box {
            IconButton(onClick = { bookmarkMenu = true }) {
                Icon(Icons.Filled.Bookmarks, contentDescription = stringResource(R.string.files_bookmarks))
            }
            DropdownMenu(expanded = bookmarkMenu, onDismissRequest = { bookmarkMenu = false }) {
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.bookmark_add_current)) },
                    onClick = { bookmarkMenu = false; vm.addBookmark() },
                )
                state.bookmarks.forEach { path ->
                    DropdownMenuItem(
                        text = { Text(path, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        trailingIcon = {
                            IconButton(onClick = { vm.removeBookmark(path) }) {
                                Icon(Icons.Filled.Close, contentDescription = stringResource(R.string.bookmark_remove))
                            }
                        },
                        onClick = { bookmarkMenu = false; vm.openBookmark(path) },
                    )
                }
            }
        }
        Box {
            IconButton(onClick = { sortMenu = true }) {
                Icon(Icons.AutoMirrored.Filled.Sort, contentDescription = stringResource(R.string.files_sort))
            }
            DropdownMenu(expanded = sortMenu, onDismissRequest = { sortMenu = false }) {
                SortField.entries.forEach { field ->
                    val selected = state.sort.field == field
                    val arrow = if (!selected) "" else if (state.sort.ascending) " ↑" else " ↓"
                    DropdownMenuItem(
                        text = { Text(stringResource(sortLabel(field)) + arrow) },
                        onClick = {
                            vm.setSort(
                                if (selected) state.sort.copy(ascending = !state.sort.ascending) else SortSpec(field),
                            )
                            sortMenu = false
                        },
                    )
                }
            }
        }
        IconButton(onClick = vm::openTools) {
            Icon(Icons.Filled.Build, contentDescription = stringResource(R.string.files_tools))
        }
        Box {
            IconButton(onClick = { moreMenu = true }) {
                Icon(Icons.Filled.MoreVert, contentDescription = stringResource(R.string.action_more))
            }
            DropdownMenu(expanded = moreMenu, onDismissRequest = { moreMenu = false }) {
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.files_hidden)) },
                    trailingIcon = { if (state.showHidden) Icon(Icons.Filled.Check, contentDescription = null) },
                    onClick = { moreMenu = false; vm.toggleHidden() },
                )
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.files_trash)) },
                    onClick = { moreMenu = false; vm.openTrash() },
                )
            }
        }
    }
}

/** Bilah lokasi: tombol naik dan segmen folder yang bisa diketuk. */
@Composable
internal fun LocationBar(
    path: String,
    rootPath: String,
    onActivate: () -> Unit,
    onUp: () -> Unit,
    onOpen: (String) -> Unit,
) {
    val crumbs = remember(path, rootPath) { Breadcrumbs.of(path, rootPath) }
    val scroll = rememberScrollState()
    // Segmen terdalam harus selalu terlihat.
    LaunchedEffect(path, scroll.maxValue) { scroll.scrollTo(scroll.maxValue) }
    Surface(
        color = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(18.dp),
        border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f)),
        modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp),
    ) {
        Row(Modifier.clickable(onClick = onActivate), verticalAlignment = Alignment.CenterVertically) {
            IconButton(enabled = path != rootPath, onClick = onUp) {
                Icon(Icons.Filled.ArrowUpward, contentDescription = stringResource(R.string.files_up))
            }
            Row(Modifier.weight(1f).horizontalScroll(scroll), verticalAlignment = Alignment.CenterVertically) {
                crumbs.forEachIndexed { i, crumb ->
                    if (i > 0) {
                        Icon(
                            Icons.AutoMirrored.Filled.KeyboardArrowRight,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                            tint = MaterialTheme.colorScheme.outline,
                        )
                    }
                    val last = i == crumbs.lastIndex
                    Text(
                        text = if (crumb.isRoot) stringResource(R.string.location_root) else crumb.label,
                        maxLines = 1,
                        style = MaterialTheme.typography.labelLarge,
                        color = if (last) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier
                            .clickable { if (last) onActivate() else onOpen(crumb.path) }
                            .padding(horizontal = 6.dp, vertical = 14.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun BarButton(icon: ImageVector, @StringRes label: Int, enabled: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val color = MaterialTheme.colorScheme.onSurface.copy(alpha = if (enabled) 1f else 0.38f)
    Column(
        modifier = modifier.clickable(enabled = enabled, role = Role.Button, onClick = onClick).padding(vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(icon, contentDescription = null, tint = color)
        Text(
            stringResource(label),
            color = color,
            style = MaterialTheme.typography.labelSmall,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
internal fun ActionBar(
    selectedCount: Int,
    dual: Boolean,
    onNewFolder: () -> Unit,
    onRename: () -> Unit,
    onTrash: () -> Unit,
    onDeletePermanently: () -> Unit,
    onCopy: () -> Unit,
    onMove: () -> Unit,
    onSelectAll: () -> Unit,
    onInvert: () -> Unit,
    onClear: () -> Unit,
    onProperties: () -> Unit,
    canExtract: Boolean,
    canOpenInTab: Boolean,
    onCompress: () -> Unit,
    onAdvancedCompress: () -> Unit,
    onBackupSelected: () -> Unit,
    onSignApkSet: () -> Unit,
    canSignApkSet: Boolean,
    onExtract: () -> Unit,
    onOpenInTab: () -> Unit,
    onBatchRename: () -> Unit,
    canCloneApk: Boolean,
    onCloneApk: () -> Unit,
) {
    var menu by remember { mutableStateOf(false) }
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainer,
        shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column {
            if (selectedCount > 0) {
                Row(Modifier.padding(start = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        stringResource(R.string.files_selected, selectedCount),
                        style = MaterialTheme.typography.labelLarge,
                        modifier = Modifier.weight(1f),
                    )
                    IconButton(onClick = onClear) {
                        Icon(Icons.Filled.Close, contentDescription = stringResource(R.string.action_clear_selection))
                    }
                }
            }
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                val cell = Modifier.weight(1f)
                if (selectedCount == 0) {
                    BarButton(Icons.Filled.CreateNewFolder, R.string.bar_new_folder, true, cell, onNewFolder)
                    BarButton(Icons.Filled.SelectAll, R.string.bar_select_all, true, cell, onSelectAll)
                } else {
                    BarButton(Icons.Filled.ContentCopy, R.string.bar_copy, dual, cell, onCopy)
                    BarButton(Icons.Filled.ContentCut, R.string.bar_move, dual, cell, onMove)
                    BarButton(Icons.Filled.DriveFileRenameOutline, R.string.bar_rename, selectedCount == 1, cell, onRename)
                    BarButton(Icons.Filled.Delete, R.string.bar_trash, true, cell, onTrash)
                }
                Box(cell) {
                    BarButton(Icons.Filled.MoreVert, R.string.bar_more, true, Modifier.fillMaxWidth()) { menu = true }
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.action_select_all)) },
                        onClick = { menu = false; onSelectAll() },
                    )
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.action_invert)) },
                        onClick = { menu = false; onInvert() },
                    )
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.action_clear_selection)) },
                        enabled = selectedCount > 0,
                        onClick = { menu = false; onClear() },
                    )
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.action_clone_apk)) },
                        enabled = canCloneApk,
                        onClick = { menu = false; onCloneApk() },
                    )
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.action_batch_rename)) },
                        enabled = selectedCount > 0,
                        onClick = { menu = false; onBatchRename() },
                    )
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.action_compress)) },
                        enabled = selectedCount > 0,
                        onClick = { menu = false; onCompress() },
                    )
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.action_compress_advanced)) },
                        enabled = selectedCount > 0,
                        onClick = { menu = false; onAdvancedCompress() },
                    )
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.action_backup_selected)) },
                        enabled = selectedCount > 0,
                        onClick = { menu = false; onBackupSelected() },
                    )
                    if (canSignApkSet) {
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.action_sign_apk_set)) },
                            onClick = { menu = false; onSignApkSet() },
                        )
                    }
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.action_extract)) },
                        enabled = canExtract,
                        onClick = { menu = false; onExtract() },
                    )
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.action_open_new_tab)) },
                        enabled = canOpenInTab,
                        onClick = { menu = false; onOpenInTab() },
                    )
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.action_delete_permanently)) },
                        enabled = selectedCount > 0,
                        onClick = { menu = false; onDeletePermanently() },
                    )
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.action_properties)) },
                        enabled = selectedCount == 1,
                        onClick = { menu = false; onProperties() },
                    )
                }
                }
            }
        }
    }
}
