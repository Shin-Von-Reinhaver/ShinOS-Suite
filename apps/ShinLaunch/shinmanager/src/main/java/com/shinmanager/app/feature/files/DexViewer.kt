package com.shinmanager.app.feature.files

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.shinmanager.app.R

@Composable
internal fun DexViewerBody(state: ViewerState.Dex, vm: FilesViewModel, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxSize().padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(state.file.name, style = MaterialTheme.typography.titleMedium)
        when {
            state.loading -> CircularProgressIndicator()
            state.failed || state.metadata == null -> Text(stringResource(R.string.dex_view_failed))
            else -> {
                val dex = state.metadata
                Text(stringResource(R.string.dex_view_version, dex.version))
                Text(stringResource(R.string.dex_view_counts, dex.stringCount, dex.typeCount, dex.protoCount, dex.fieldCount, dex.methodCount, dex.classCount))
                Text(stringResource(R.string.dex_view_size_checksum, dex.fileSize, dex.checksum), style = MaterialTheme.typography.bodySmall)
                OutlinedTextField(
                    value = state.search,
                    onValueChange = vm::onDexSearchChange,
                    label = { Text(stringResource(R.string.dex_view_search)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                val filtered = dex.strings.withIndex().filter {
                    state.search.isBlank() || it.value.contains(state.search, ignoreCase = true)
                }
                Text(stringResource(R.string.dex_view_strings, filtered.size, dex.stringCount), style = MaterialTheme.typography.labelMedium)
                LazyColumn(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    itemsIndexed(filtered) { _, item ->
                        Card(Modifier.fillMaxWidth()) {
                            Column(Modifier.padding(8.dp)) {
                                Text("#${item.index}", style = MaterialTheme.typography.labelSmall)
                                Text(item.value, style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }
                }
            }
        }
        Text(stringResource(R.string.dex_view_read_only), style = MaterialTheme.typography.bodySmall)
    }
}
