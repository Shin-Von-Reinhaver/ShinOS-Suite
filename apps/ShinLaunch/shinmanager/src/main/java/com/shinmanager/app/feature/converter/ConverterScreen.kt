package com.shinmanager.app.feature.converter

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
import androidx.compose.material3.FilterChip
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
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
fun ConverterScreen(modifier: Modifier = Modifier, vm: ConverterViewModel = hiltViewModel()) {
    val state by vm.state.collectAsStateWithLifecycle()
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
            if (state.images.isEmpty()) {
                item { Text(stringResource(R.string.converter_empty), Modifier.padding(16.dp)) }
            }
            items(state.images, key = { it.path }) { image ->
                ListItem(
                    modifier = Modifier.clickable(enabled = !state.busy) { vm.toggle(image.path) },
                    leadingContent = { Checkbox(checked = image.path in state.selected, onCheckedChange = null) },
                    headlineContent = { Text(image.name) },
                )
            }
        }
        Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            state.result?.let { (ok, total) -> Text(stringResource(R.string.converter_done, ok, total)) }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutputFormat.entries.forEach { format ->
                    FilterChip(
                        selected = state.format == format,
                        onClick = { vm.setFormat(format) },
                        label = { Text(format.label) },
                    )
                }
            }
            Text(stringResource(R.string.converter_note), style = MaterialTheme.typography.bodySmall)
            Button(
                onClick = vm::convert,
                enabled = state.selected.isNotEmpty() && !state.busy,
                modifier = Modifier.fillMaxWidth(),
            ) { Text(stringResource(R.string.converter_run, state.selected.size)) }
        }
    }
}
