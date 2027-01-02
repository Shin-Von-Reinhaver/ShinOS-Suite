package com.shinmanager.app.feature.organizer

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.shinmanager.app.R
import com.shinmanager.app.feature.common.FolderRow
import com.shinmanager.app.feature.common.NeedAccess
import com.shinmanager.app.feature.common.SectionCard
import com.shinmanager.app.feature.files.LocationBar
import java.io.File

@Composable
fun OrganizerScreen(modifier: Modifier = Modifier, vm: OrganizerViewModel = hiltViewModel()) {
    val state by vm.state.collectAsStateWithLifecycle()
    var confirm by remember { mutableStateOf(false) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { vm.refresh() }
    if (!state.hasAccess) return NeedAccess(vm::refresh, modifier)
    val folder = state.folder ?: return
    val count = state.plan.sumOf { it.files.size }

    Column(modifier.fillMaxSize()) {
        LocationBar(
            path = folder.absolutePath,
            rootPath = state.root,
            onActivate = {},
            onUp = { folder.parentFile?.let { vm.open(it) } },
            onOpen = { vm.open(File(it)) },
        )
        if (state.busy) LinearProgressIndicator(Modifier.fillMaxWidth())
        LazyColumn(
            Modifier.weight(1f),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            state.done?.let { done ->
                item {
                    SectionCard {
                        Row(Modifier.padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                stringResource(R.string.organizer_done, done.moves.size, done.failed),
                                Modifier.weight(1f),
                            )
                            TextButton(enabled = !state.busy, onClick = vm::undo) {
                                Text(stringResource(R.string.action_undo))
                            }
                        }
                    }
                }
            }
            if (state.undoFailed > 0) {
                item { Text(stringResource(R.string.organizer_undo_failed, state.undoFailed)) }
            }
            item {
                SectionCard(stringResource(R.string.organizer_plan)) {
                    if (state.plan.isEmpty()) {
                        Text(stringResource(R.string.organizer_empty), Modifier.padding(16.dp))
                    }
                    state.plan.forEach { group ->
                        ListItem(
                            colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                            headlineContent = { Text(stringResource(folderNameRes(group.category))) },
                            supportingContent = {
                                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Text(group.files.take(3).joinToString { it.name }, maxLines = 2)
                                    LinearProgressIndicator(progress = { group.files.size / count.coerceAtLeast(1).toFloat() }, modifier = Modifier.fillMaxWidth())
                                }
                            },
                            trailingContent = {
                                Text("${group.files.size}", style = MaterialTheme.typography.titleMedium)
                            },
                        )
                    }
                }
            }
            item { Text(stringResource(R.string.organizer_note), style = MaterialTheme.typography.bodySmall) }
            if (state.subfolders.isNotEmpty()) {
                item { Text(stringResource(R.string.folder_pick), style = MaterialTheme.typography.titleSmall) }
                items(state.subfolders, key = { it.path }) { FolderRow(it) { vm.open(it) } }
            }
        }
        Button(
            onClick = { confirm = true },
            enabled = count > 0 && !state.busy,
            modifier = Modifier.fillMaxWidth().padding(16.dp),
        ) { Text(stringResource(R.string.organizer_run, count)) }
    }

    if (confirm) {
        AlertDialog(
            onDismissRequest = { confirm = false },
            title = { Text(stringResource(R.string.organizer_run, count)) },
            text = { Text(stringResource(R.string.organizer_confirm, folder.absolutePath)) },
            confirmButton = {
                TextButton(onClick = { confirm = false; vm.organize() }) { Text(stringResource(R.string.action_ok)) }
            },
            dismissButton = { TextButton(onClick = { confirm = false }) { Text(stringResource(R.string.action_cancel)) } },
        )
    }
}
