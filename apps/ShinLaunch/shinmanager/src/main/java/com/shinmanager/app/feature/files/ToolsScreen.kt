package com.shinmanager.app.feature.files

import android.text.format.Formatter
import androidx.annotation.StringRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.shinmanager.app.R
import com.shinmanager.app.feature.files.domain.AppDetails
import com.shinmanager.app.feature.files.domain.AppEntry
import com.shinmanager.app.feature.files.domain.AppFilter
import com.shinmanager.app.feature.files.domain.AppList
import com.shinmanager.app.feature.files.domain.AppSort
import com.shinmanager.app.feature.files.domain.CompareStatus
import com.shinmanager.app.feature.files.domain.FileCategory
import androidx.core.graphics.drawable.toBitmap
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
internal fun ToolsScreen(tools: ToolsUiState, vm: FilesViewModel, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxSize()) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp, top = 10.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    stringResource(R.string.tools_title),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold,
                )
                Text(
                    stringResource(R.string.tools_scope, tools.root.absolutePath),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            TextButton(onClick = vm::closeTools) { Text(stringResource(R.string.action_close)) }
        }
        Surface(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp),
            shape = RoundedCornerShape(18.dp),
            color = MaterialTheme.colorScheme.surfaceContainer,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)),
        ) {
            ScrollableTabRow(
                selectedTabIndex = tools.tab.ordinal,
                edgePadding = 6.dp,
                containerColor = androidx.compose.ui.graphics.Color.Transparent,
                divider = {},
            ) {
                ToolTab.entries.forEach { tab ->
                    Tab(
                        selected = tab == tools.tab,
                        onClick = { vm.updateTools { it.copy(tab = tab) } },
                        text = { Text(stringResource(tabLabel(tab))) },
                    )
                }
            }
        }
        when (tools.tab) {
            ToolTab.SEARCH -> SearchTab(tools, vm)
            ToolTab.STORAGE -> StorageTab(tools, vm)
            ToolTab.DUPLICATES -> DuplicatesTab(tools, vm)
            ToolTab.COMPARE -> CompareTab(tools, vm)
            ToolTab.APPS -> AppsTab(tools, vm)
        }
    }
}

@StringRes
private fun tabLabel(tab: ToolTab): Int = when (tab) {
    ToolTab.SEARCH -> R.string.tab_search
    ToolTab.STORAGE -> R.string.tab_storage
    ToolTab.DUPLICATES -> R.string.tab_duplicates
    ToolTab.COMPARE -> R.string.tab_compare
    ToolTab.APPS -> R.string.tab_apps
}

@Composable
private fun RunRow(running: Boolean, onRun: () -> Unit, onCancel: () -> Unit) {
    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f)),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    stringResource(R.string.tools_title),
                    style = MaterialTheme.typography.titleSmall,
                )
                Text(
                    stringResource(if (running) R.string.tools_cancel else R.string.tools_run),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (running) {
                CircularProgressIndicator(Modifier.size(24.dp), strokeWidth = 2.dp)
                Button(onClick = onCancel) { Text(stringResource(R.string.tools_cancel)) }
            } else {
                Button(onClick = onRun) { Text(stringResource(R.string.tools_run)) }
            }
        }
    }
}

private val ContentPadding = PaddingValues(12.dp)

// ------------------------------------------------------------ cari

@Composable
private fun SearchTab(t: ToolsUiState, vm: FilesViewModel) {
    val outcome = t.search
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = ContentPadding,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item {
            OutlinedTextField(
                value = t.name,
                onValueChange = { v -> vm.updateTools { it.copy(name = v) } },
                label = { Text(stringResource(R.string.search_name)) },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth(),
            )
        }
        item {
            OutlinedTextField(
                value = t.extensions,
                onValueChange = { v -> vm.updateTools { it.copy(extensions = v) } },
                label = { Text(stringResource(R.string.search_ext)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
        }
        item {
            OutlinedTextField(
                value = t.content,
                onValueChange = { v -> vm.updateTools { it.copy(content = v) } },
                label = { Text(stringResource(R.string.search_content)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
        }
        item {
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Switch(checked = t.regex, onCheckedChange = { v -> vm.updateTools { it.copy(regex = v) } })
                Text(stringResource(R.string.search_regex))
                Switch(checked = t.caseSensitive, onCheckedChange = { v -> vm.updateTools { it.copy(caseSensitive = v) } })
                Text(stringResource(R.string.search_case))
            }
        }
        item { Text(stringResource(R.string.search_note_content), style = MaterialTheme.typography.bodySmall) }
        item { RunRow(t.running, onRun = vm::runSearch, onCancel = vm::cancelTool) }
        if (outcome != null) {
            item {
                val text = when {
                    outcome.invalidPattern -> stringResource(R.string.search_invalid)
                    else -> buildString {
                        append(stringResource(R.string.search_results, outcome.hits.size, outcome.scanned))
                        if (outcome.truncated) append(' ').append(stringResource(R.string.search_truncated))
                        if (outcome.cancelled) append(' ').append(stringResource(R.string.search_cancelled))
                        if (outcome.inaccessibleDirectories > 0) append(' ').append(
                            stringResource(R.string.scan_inaccessible, outcome.inaccessibleDirectories),
                        )
                    }
                }
                Text(text, style = MaterialTheme.typography.bodyMedium)
            }
            items(outcome.hits) { hit ->
                val relative = hit.file.absolutePath.removePrefix(t.root.absolutePath).trimStart('/')
                Card(
                    modifier = Modifier.fillMaxWidth().clickable { vm.revealInPane(hit.file) },
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.58f)),
                    border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)),
                ) {
                    ListItem(
                        headlineContent = { Text(hit.file.name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        supportingContent = { Text(relative, maxLines = 2, overflow = TextOverflow.Ellipsis) },
                    )
                }
            }
        }
    }
}

// ------------------------------------------------------------ penyimpanan

@Composable
private fun StorageTab(t: ToolsUiState, vm: FilesViewModel) {
    val context = LocalContext.current
    val report = t.storage
    fun size(bytes: Long) = Formatter.formatShortFileSize(context, bytes)
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = ContentPadding,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item { RunRow(t.running, onRun = vm::runStorageAnalysis, onCancel = vm::cancelTool) }
        if (report != null) {
            item {
                Text(
                    stringResource(R.string.storage_summary, size(report.totalBytes), report.files, report.folders),
                    style = MaterialTheme.typography.bodyMedium,
                )
                if (report.cancelled) Text(stringResource(R.string.storage_cancelled), style = MaterialTheme.typography.bodySmall)
                if (report.inaccessibleDirectories > 0) Text(
                    stringResource(R.string.scan_inaccessible, report.inaccessibleDirectories),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                )
            }
            item { Text(stringResource(R.string.storage_categories), style = MaterialTheme.typography.titleSmall) }
            items(report.byCategory.entries.filter { it.value > 0 }.sortedByDescending { it.value }) { (category, bytes) ->
                Text("${stringResource(categoryLabel(category))}: ${size(bytes)}")
            }
            item { Text(stringResource(R.string.storage_largest_files), style = MaterialTheme.typography.titleSmall) }
            items(report.largestFiles) { f ->
                Card(
                    modifier = Modifier.fillMaxWidth().clickable { vm.revealInPane(File(f.path)) },
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.62f)),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                ) {
                    ListItem(
                        headlineContent = { Text(File(f.path).name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        supportingContent = { Text(size(f.bytes)) },
                    )
                }
            }
            item { Text(stringResource(R.string.storage_largest_items), style = MaterialTheme.typography.titleSmall) }
            items(report.largestChildren) { c ->
                Card(
                    modifier = Modifier.fillMaxWidth().clickable { vm.revealInPane(File(c.path)) },
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.62f)),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                ) {
                    ListItem(
                        headlineContent = { Text(File(c.path).name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        supportingContent = { Text(size(c.bytes)) },
                    )
                }
            }
        }
    }
}

@StringRes
private fun categoryLabel(category: FileCategory): Int = when (category) {
    FileCategory.IMAGES -> R.string.category_images
    FileCategory.VIDEO -> R.string.category_video
    FileCategory.AUDIO -> R.string.category_audio
    FileCategory.DOCUMENTS -> R.string.category_documents
    FileCategory.ARCHIVES -> R.string.category_archives
    FileCategory.APPS -> R.string.category_apps
    FileCategory.OTHER -> R.string.category_other
}

// ------------------------------------------------------------ duplikat

@Composable
private fun DuplicatesTab(t: ToolsUiState, vm: FilesViewModel) {
    val context = LocalContext.current
    val report = t.duplicates
    fun size(bytes: Long) = Formatter.formatShortFileSize(context, bytes)
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = ContentPadding,
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        item { Text(stringResource(R.string.dup_note), style = MaterialTheme.typography.bodySmall) }
        item { RunRow(t.running, onRun = vm::runDuplicateScan, onCancel = vm::cancelTool) }
        if (report != null) {
            item {
                val text = when {
                    report.cancelled -> stringResource(R.string.dup_cancelled)
                    report.groups.isEmpty() -> stringResource(R.string.dup_none)
                    else -> stringResource(
                        R.string.dup_summary,
                        report.groups.size,
                        size(report.groups.sumOf { it.reclaimableBytes }),
                    )
                }
                Text(text, style = MaterialTheme.typography.bodyMedium)
                if (report.inaccessibleDirectories > 0) Text(
                    stringResource(R.string.scan_inaccessible, report.inaccessibleDirectories),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                )
            }
            if (report.groups.isNotEmpty()) {
                item {
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        TextButton(onClick = vm::selectDuplicateExtras) { Text(stringResource(R.string.dup_select_extras)) }
                        TextButton(enabled = t.dupSelection.isNotEmpty(), onClick = vm::clearDuplicateSelection) {
                            Text(stringResource(R.string.action_clear_selection))
                        }
                        Button(enabled = t.dupSelection.isNotEmpty(), onClick = vm::trashSelectedDuplicates) {
                            Text(stringResource(R.string.dup_trash, t.dupSelection.size))
                        }
                    }
                }
            }
            report.groups.forEach { group ->
                item {
                    Text(
                        stringResource(R.string.dup_group, group.files.size, size(group.size)),
                        style = MaterialTheme.typography.titleSmall,
                        modifier = Modifier.padding(top = 8.dp),
                    )
                }
                items(group.files) { file ->
                    val path = file.absolutePath
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Checkbox(checked = path in t.dupSelection, onCheckedChange = { vm.toggleDuplicate(path) })
                        Text(
                            path.removePrefix(t.root.absolutePath).trimStart('/'),
                            style = MaterialTheme.typography.bodySmall,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }
}

// ------------------------------------------------------------ bandingkan

@Composable
private fun CompareTab(t: ToolsUiState, vm: FilesViewModel) {
    val context = LocalContext.current
    val report = t.compare
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = ContentPadding,
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        item { Text(stringResource(R.string.cmp_note), style = MaterialTheme.typography.bodySmall) }
        item {
            Text(
                stringResource(R.string.cmp_scope, t.compareLeft.absolutePath, t.compareRight.absolutePath),
                style = MaterialTheme.typography.labelSmall,
            )
        }
        item {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Switch(checked = t.compareContent, onCheckedChange = { v -> vm.updateTools { it.copy(compareContent = v) } })
                Text(stringResource(R.string.cmp_content))
            }
        }
        item {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Switch(checked = t.compareShowSame, onCheckedChange = { v -> vm.updateTools { it.copy(compareShowSame = v) } })
                Text(stringResource(R.string.cmp_show_same))
            }
        }
        item { RunRow(t.running, onRun = vm::runCompare, onCancel = vm::cancelTool) }
        if (report != null) {
            item {
                Text(
                    stringResource(
                        R.string.cmp_summary,
                        report.count(CompareStatus.DIFFERENT) + report.count(CompareStatus.TYPE_MISMATCH),
                        report.count(CompareStatus.ONLY_LEFT),
                        report.count(CompareStatus.ONLY_RIGHT),
                        report.count(CompareStatus.SAME),
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                )
                if (report.invalidRoots) Text(
                    stringResource(R.string.cmp_invalid_roots),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                )
                if (report.cancelled) Text(stringResource(R.string.cmp_cancelled), style = MaterialTheme.typography.bodySmall)
            }
            items(report.entries.filter { t.compareShowSame || it.status != CompareStatus.SAME }) { entry ->
                val sizes = listOfNotNull(
                    entry.leftSize?.let { "L: ${Formatter.formatShortFileSize(context, it)}" },
                    entry.rightSize?.let { "R: ${Formatter.formatShortFileSize(context, it)}" },
                ).joinToString("  ")
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.62f)),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                ) {
                    ListItem(
                        headlineContent = { Text(entry.relativePath, maxLines = 2, overflow = TextOverflow.Ellipsis) },
                        supportingContent = { Text(listOf(stringResource(compareLabel(entry.status)), sizes).filter { it.isNotEmpty() }.joinToString(" - ")) },
                    )
                }
            }
        }
    }
}

@StringRes
private fun compareLabel(status: CompareStatus): Int = when (status) {
    CompareStatus.ONLY_LEFT -> R.string.cmp_only_left
    CompareStatus.ONLY_RIGHT -> R.string.cmp_only_right
    CompareStatus.DIFFERENT -> R.string.cmp_different
    CompareStatus.SAME -> R.string.cmp_same
    CompareStatus.TYPE_MISMATCH -> R.string.cmp_type
}

// ------------------------------------------------------------ aplikasi

@Composable
private fun AppsTab(t: ToolsUiState, vm: FilesViewModel) {
    val context = LocalContext.current
    LaunchedEffect(Unit) { vm.ensureAppsLoaded() }
    val apps = t.apps
    val visible = remember(apps, t.appQuery, t.appFilter, t.appSort, t.appAscending) {
        AppList.apply(apps.orEmpty(), t.appQuery, t.appFilter, t.appSort, t.appAscending)
    }
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = ContentPadding,
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        item { Text(stringResource(R.string.apps_note), style = MaterialTheme.typography.bodySmall) }
        item {
            OutlinedTextField(
                value = t.appQuery,
                onValueChange = { v -> vm.updateTools { it.copy(appQuery = v) } },
                label = { Text(stringResource(R.string.apps_search)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
        }
        item {
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                AppFilter.entries.forEach { f ->
                    TextButton(onClick = { vm.updateTools { it.copy(appFilter = f) } }) {
                        val label = stringResource(filterLabel(f))
                        Text(if (t.appFilter == f) "[$label]" else label)
                    }
                }
                AppSort.entries.forEach { sort ->
                    TextButton(
                        onClick = {
                            vm.updateTools {
                                if (it.appSort == sort) it.copy(appAscending = !it.appAscending) else it.copy(appSort = sort, appAscending = true)
                            }
                        },
                    ) {
                        val arrow = if (t.appSort != sort) "" else if (t.appAscending) " ↑" else " ↓"
                        Text(stringResource(sortLabelRes(sort)) + arrow)
                    }
                }
            }
        }
        if (t.appsLoading) {
            item { Text(stringResource(R.string.apps_loading)) }
        } else if (apps != null) {
            item { Text(stringResource(R.string.apps_count, visible.size), style = MaterialTheme.typography.labelMedium) }
            items(visible) { app ->
                Card(
                    modifier = Modifier.fillMaxWidth().clickable { vm.showAppDetails(app.packageName) },
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.62f)),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                ) {
                    ListItem(
                        leadingContent = { AppIcon(app.packageName) },
                        headlineContent = {
                            val badge = buildList {
                                if (app.isSystem) add(stringResource(R.string.app_system_badge))
                                if (!app.enabled) add(stringResource(R.string.app_disabled))
                            }.joinToString(", ")
                            Text(
                                if (badge.isEmpty()) app.label else "${app.label} ($badge)",
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        },
                        supportingContent = {
                            Text(
                                "${app.packageName} · ${app.versionName ?: app.versionCode} · ${Formatter.formatShortFileSize(context, app.apkSize)}",
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                        },
                    )
                }
            }
        }
    }
    t.appDetails?.let { AppDetailsDialog(it, vm) }
}

@StringRes
private fun filterLabel(filter: AppFilter): Int = when (filter) {
    AppFilter.USER -> R.string.apps_filter_user
    AppFilter.SYSTEM -> R.string.apps_filter_system
    AppFilter.ALL -> R.string.apps_filter_all
}

@StringRes
private fun sortLabelRes(sort: AppSort): Int = when (sort) {
    AppSort.NAME -> R.string.sort_name
    AppSort.SIZE -> R.string.sort_size
    AppSort.INSTALLED -> R.string.apps_sort_install
    AppSort.UPDATED -> R.string.apps_sort_update
}

@Composable
private fun AppDetailsDialog(details: AppDetails, vm: FilesViewModel) {
    val context = LocalContext.current
    val app = details.entry
    val date = java.text.DateFormat.getDateTimeInstance(java.text.DateFormat.MEDIUM, java.text.DateFormat.SHORT)
    AlertDialog(
        onDismissRequest = vm::closeAppDetails,
        title = { Text(app.label, maxLines = 2, overflow = TextOverflow.Ellipsis) },
        text = {
            Column(
                Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Surface(color = MaterialTheme.colorScheme.surfaceContainer, shape = RoundedCornerShape(14.dp)) {
                    Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Text(app.packageName, style = MaterialTheme.typography.bodyMedium)
                        Text(
                            "${app.versionName ?: "-"} (${app.versionCode}) • ${Formatter.formatFileSize(context, app.apkSize)}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                DetailRow(R.string.app_sdk, "${details.minSdk} / ${details.targetSdk}")
                DetailRow(R.string.app_installed, date.format(java.util.Date(app.installTime)))
                DetailRow(R.string.app_updated, date.format(java.util.Date(app.updateTime)))
                DetailRow(R.string.app_enabled, stringResource(if (app.enabled) R.string.value_yes else R.string.value_no))
                DetailRow(R.string.app_sources, details.sourcePaths.joinToString("\n"))
                if (details.certSha256.isNotEmpty()) {
                    DetailRow(R.string.app_certs, details.certSha256.joinToString("\n"))
                }
                Text(
                    stringResource(R.string.app_permissions, details.permissions.size),
                    style = MaterialTheme.typography.titleSmall,
                )
                details.permissions.forEach { p ->
                    val state = stringResource(if (p.granted) R.string.app_perm_granted else R.string.app_perm_denied)
                    Surface(color = MaterialTheme.colorScheme.surfaceContainerLow, shape = RoundedCornerShape(9.dp)) {
                        Row(
                            Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 7.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(p.name.removePrefix("android.permission."), style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                            Text(state, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
                Surface(color = MaterialTheme.colorScheme.surfaceContainer, shape = RoundedCornerShape(14.dp)) {
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 4.dp, vertical = 2.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                    TextButton(onClick = { launchApp(context, app, vm) }) { Text(stringResource(R.string.app_open)) }
                    TextButton(onClick = { openAppSettings(context, app.packageName) }) { Text(stringResource(R.string.app_settings)) }
                    TextButton(onClick = { vm.exportApk(app.packageName); vm.closeAppDetails() }) {
                        Text(stringResource(R.string.app_export))
                    }
                    TextButton(onClick = { vm.openCloneForInstalled(details); vm.closeAppDetails() }) {
                        Text(stringResource(R.string.action_clone_apk))
                    }
                    TextButton(enabled = !app.isSystem, onClick = { uninstall(context, app.packageName) }) {
                        Text(stringResource(R.string.app_uninstall))
                    }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = vm::closeAppDetails) { Text(stringResource(R.string.action_close)) } },
    )
}

@Composable
private fun DetailRow(@StringRes label: Int, value: String) {
    Surface(color = MaterialTheme.colorScheme.surfaceContainerLow, shape = RoundedCornerShape(10.dp)) {
        Column(
            Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(stringResource(label), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(value, style = MaterialTheme.typography.bodySmall)
        }
    }
}

private fun launchApp(context: android.content.Context, app: AppEntry, vm: FilesViewModel) {
    val intent = context.packageManager.getLaunchIntentForPackage(app.packageName)
    if (intent == null) {
        vm.postMessage(UiMessage(R.string.app_cannot_open))
    } else {
        try {
            context.startActivity(intent)
        } catch (e: android.content.ActivityNotFoundException) {
            vm.postMessage(UiMessage(R.string.app_cannot_open))
        }
    }
}

private fun openAppSettings(context: android.content.Context, packageName: String) {
    val intent = android.content.Intent(
        android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
        android.net.Uri.parse("package:$packageName"),
    )
    try {
        context.startActivity(intent)
    } catch (e: android.content.ActivityNotFoundException) {
        // Perangkat tanpa halaman ini: tidak ada yang bisa dilakukan.
    }
}

/** Pencopotan selalu lewat dialog konfirmasi sistem; ShinManager tidak mencopot diam-diam. */
private fun uninstall(context: android.content.Context, packageName: String) {
    val intent = android.content.Intent(
        android.content.Intent.ACTION_DELETE,
        android.net.Uri.parse("package:$packageName"),
    )
    try {
        context.startActivity(intent)
    } catch (e: android.content.ActivityNotFoundException) {
        // Tidak ada penangan pencopotan.
    }
}

/** Ikon dimuat malas di thread IO hanya untuk baris yang tampil, lalu diperkecil agar hemat memori. */
@Composable
private fun AppIcon(packageName: String) {
    val context = LocalContext.current
    val icon by produceState<ImageBitmap?>(initialValue = null, packageName) {
        value = withContext(Dispatchers.IO) {
            try {
                context.packageManager.getApplicationIcon(packageName).toBitmap(96, 96).asImageBitmap()
            } catch (e: android.content.pm.PackageManager.NameNotFoundException) {
                null
            } catch (e: RuntimeException) {
                null
            }
        }
    }
    val bitmap = icon
    if (bitmap != null) {
        Image(bitmap = bitmap, contentDescription = null, modifier = Modifier.size(40.dp))
    } else {
        Spacer(Modifier.size(40.dp))
    }
}
