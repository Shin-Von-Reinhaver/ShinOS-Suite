package com.shinmanager.app.feature.files

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.shinmanager.app.R

@Composable
internal fun DatabaseViewerBody(
    state: ViewerState.Database,
    vm: FilesViewModel,
    modifier: Modifier = Modifier,
) {
    Column(modifier.fillMaxSize().padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(state.file.name, style = MaterialTheme.typography.titleMedium)
        OutlinedTextField(
            value = state.queryText,
            onValueChange = vm::onDatabaseQueryChange,
            label = { Text(stringResource(R.string.database_query_hint)) },
            minLines = 2,
            maxLines = 4,
            enabled = !state.loading,
            modifier = Modifier.fillMaxWidth(),
        )
        TextButton(
            onClick = vm::runDatabaseQuery,
            enabled = !state.loading && state.queryText.isNotBlank(),
        ) {
            Text(stringResource(R.string.database_query_run))
        }
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())) {
            state.tables.forEach { table ->
                TextButton(
                    onClick = { vm.selectDatabaseTable(table) },
                    enabled = !state.loading,
                ) {
                    Text(
                        table,
                        color = if (table == state.selectedTable) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.onSurface,
                    )
                }
            }
        }
        when {
            state.loading -> CircularProgressIndicator()
            state.failed || state.preview == null -> Text(stringResource(R.string.database_view_failed))
            else -> {
                Text(
                    stringResource(R.string.database_view_rows, state.preview.tableName, state.preview.rows.size),
                    style = MaterialTheme.typography.labelMedium,
                )
                LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    itemsIndexed(state.preview.rows) { index, row ->
                        Card(Modifier.fillMaxWidth()) {
                            Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(stringResource(R.string.database_view_row, index + 1), style = MaterialTheme.typography.labelSmall)
                                row.forEachIndexed { columnIndex, value ->
                                    val column = state.preview.columns.getOrNull(columnIndex).orEmpty()
                                    Text("$column: $value", style = MaterialTheme.typography.bodySmall)
                                }
                            }
                        }
                    }
                }
            }
        }
        Text(stringResource(R.string.database_view_read_only), style = MaterialTheme.typography.bodySmall)
        Text(stringResource(R.string.database_query_warning), style = MaterialTheme.typography.bodySmall)
    }
}
