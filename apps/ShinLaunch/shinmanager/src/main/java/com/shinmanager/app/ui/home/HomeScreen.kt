package com.shinmanager.app.ui.home

import android.text.format.Formatter
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.shinmanager.app.R
import com.shinmanager.app.core.feature.FeatureManifest
import com.shinmanager.app.core.feature.FeatureStatus
import com.shinmanager.app.feature.system.activityLabel
import com.shinmanager.app.navigation.Destination
import java.text.DateFormat
import java.util.Date

private val QuickActions = listOf(
    Destination.Files,
    Destination.History,
    Destination.Backup,
    Destination.Privacy,
)

@Composable
fun HomeScreen(
    onNavigate: (Destination) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: HomeViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    var showFeatures by rememberSaveable { mutableStateOf(false) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { viewModel.refresh() }
    val context = LocalContext.current
    val dateFormat = DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT)

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        item { Text(stringResource(R.string.home_title), style = MaterialTheme.typography.headlineSmall) }
        item { Text(stringResource(R.string.home_intro), style = MaterialTheme.typography.bodyMedium) }

        item {
            Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(24.dp), border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(stringResource(R.string.home_storage_title), style = MaterialTheme.typography.titleMedium)
                    val storage = state.storage
                    if (storage != null) {
                        LinearProgressIndicator(progress = { storage.usedFraction }, modifier = Modifier.fillMaxWidth())
                        Text(
                            stringResource(
                                R.string.home_storage_value,
                                Formatter.formatShortFileSize(context, storage.used),
                                Formatter.formatShortFileSize(context, storage.total),
                                Formatter.formatShortFileSize(context, storage.free),
                            ),
                            style = MaterialTheme.typography.bodySmall,
                        )
                    } else {
                        Text(stringResource(R.string.home_storage_unknown), style = MaterialTheme.typography.bodySmall)
                    }
                    Button(onClick = { onNavigate(Destination.Files) }) { Text(stringResource(R.string.home_open_files)) }
                }
            }
        }

        item { Text(stringResource(R.string.home_quick), style = MaterialTheme.typography.titleMedium) }
        items(QuickActions.chunked(2)) { row ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                row.forEach { destination ->
                    Card(Modifier.weight(1f).clickable { onNavigate(destination) }, shape = RoundedCornerShape(20.dp), border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f)), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.72f))) {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(destination.icon, contentDescription = null)
                            Text(stringResource(destination.titleRes), style = MaterialTheme.typography.titleSmall)
                        }
                    }
                }
                if (row.size == 1) Spacer(Modifier.weight(1f))
            }
        }

        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    stringResource(R.string.home_recent),
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.weight(1f),
                )
                TextButton(onClick = { onNavigate(Destination.History) }) { Text(stringResource(R.string.home_view_all)) }
            }
        }
        if (state.recent.isEmpty()) {
            item { Text(stringResource(R.string.home_recent_empty), style = MaterialTheme.typography.bodySmall) }
        } else {
            items(state.recent) { entry ->
                ListItem(
                    headlineContent = { Text(activityLabel(entry)) },
                    supportingContent = { Text(dateFormat.format(Date(entry.time))) },
                )
            }
        }

        item {
            val counts = FeatureManifest.countsByStatus()
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(stringResource(R.string.home_coverage), style = MaterialTheme.typography.titleMedium)
                    FeatureStatus.entries.forEach { status ->
                        Text("${stringResource(status.labelRes)}: ${counts[status] ?: 0}")
                    }
                    TextButton(onClick = { showFeatures = !showFeatures }) {
                        Text(stringResource(if (showFeatures) R.string.home_features_hide else R.string.home_features_show))
                    }
                }
            }
        }
        if (showFeatures) {
            items(FeatureManifest.features, key = { it.id }) { feature ->
                ListItem(
                    headlineContent = { Text(stringResource(feature.titleRes)) },
                    supportingContent = { Text(stringResource(feature.status.labelRes)) },
                )
            }
        }
    }
}
