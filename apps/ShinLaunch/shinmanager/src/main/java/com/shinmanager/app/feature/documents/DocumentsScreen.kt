package com.shinmanager.app.feature.documents

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.TextButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.shinmanager.app.R
import com.shinmanager.app.feature.common.FolderRow
import com.shinmanager.app.feature.common.NeedAccess
import com.shinmanager.app.feature.files.LocationBar
import java.io.File

@Composable
fun DocumentsScreen(modifier: Modifier = Modifier, vm: DocumentsViewModel = hiltViewModel()) {
    val state by vm.state.collectAsStateWithLifecycle()
    var askPages by remember { mutableStateOf(false) }
    var range by remember { mutableStateOf("") }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { vm.refresh() }
    if (!state.hasAccess) return NeedAccess(vm::refresh, modifier)
    val folder = state.folder ?: return

    Column(modifier.fillMaxSize()) {
        LocationBar(
            path = folder.absolutePath,
            rootPath = state.root,
            onActivate = {},
            onUp = { folder.parentFile?.let { vm.open(it) } },
            onOpen = { vm.open(File(it)) },
        )
        if (state.busy) LinearProgressIndicator(Modifier.fillMaxWidth())
        LazyColumn(Modifier.weight(1f)) {
            items(state.subfolders, key = { it.path }) { FolderRow(it) { vm.open(it) } }
            if (state.pdfs.isEmpty()) {
                item { Text(stringResource(R.string.documents_empty), Modifier.padding(16.dp)) }
            }
            items(state.pdfs, key = { it.path }) { pdf ->
                val order = state.selected.indexOf(pdf.path)
                ListItem(
                    modifier = Modifier.clickable(enabled = !state.busy) { vm.toggle(pdf.path) },
                    leadingContent = { Checkbox(checked = order >= 0, onCheckedChange = null) },
                    headlineContent = { Text(pdf.name) },
                    trailingContent = { if (order >= 0) Text("${order + 1}") },
                )
            }
        }
        Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            state.outcome?.let {
                Text(
                    stringResource(
                        when (it) {
                            PdfOutcome.OK -> R.string.documents_ok
                            PdfOutcome.BAD_PAGES -> R.string.documents_bad_pages
                            PdfOutcome.FAILED -> R.string.documents_failed
                        },
                    ),
                )
            }
            Text(stringResource(R.string.documents_note), style = MaterialTheme.typography.bodySmall)
            Button(
                onClick = vm::merge,
                enabled = state.selected.size >= 2 && !state.busy,
                modifier = Modifier.fillMaxWidth(),
            ) { Text(stringResource(R.string.documents_merge, state.selected.size)) }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                val single = state.selected.size == 1 && !state.busy
                OutlinedButton(onClick = { range = ""; askPages = true }, enabled = single, modifier = Modifier.weight(1f)) {
                    Text(stringResource(R.string.documents_extract))
                }
                OutlinedButton(onClick = vm::rotate, enabled = single, modifier = Modifier.weight(1f)) {
                    Text(stringResource(R.string.documents_rotate))
                }
            }
        }
    }

    if (askPages) {
        AlertDialog(
            onDismissRequest = { askPages = false },
            title = { Text(stringResource(R.string.documents_extract)) },
            text = {
                OutlinedTextField(
                    value = range,
                    onValueChange = { range = it },
                    singleLine = true,
                    label = { Text(stringResource(R.string.documents_pages_hint)) },
                )
            },
            confirmButton = {
                TextButton(enabled = range.isNotBlank(), onClick = { askPages = false; vm.extract(range) }) {
                    Text(stringResource(R.string.action_ok))
                }
            },
            dismissButton = { TextButton(onClick = { askPages = false }) { Text(stringResource(R.string.action_cancel)) } },
        )
    }
}
