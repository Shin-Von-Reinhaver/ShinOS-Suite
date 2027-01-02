package com.shinmanager.app.ui.home

import android.text.format.Formatter
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.CutCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontFamily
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

/** Panel "kaca": isi tembus pandang, sudut terpotong, tepi gradasi aksen. */
@Composable
fun Modifier.neonPanel(active: Boolean = false): Modifier {
    val c = MaterialTheme.colorScheme
    val shape = CutCornerShape(topStart = 18.dp, bottomEnd = 18.dp)
    return clip(shape)
        .background(c.surfaceContainerHigh.copy(alpha = if (active) 0.95f else 0.6f))
        .border(1.dp, Brush.linearGradient(listOf(c.primary, Color.Transparent, c.tertiary)), shape)
}

private val Modules = listOf(
    Destination.Files, Destination.Organizer, Destination.Documents, Destination.Converter,
    Destination.Backup, Destination.History, Destination.Privacy, Destination.Settings,
)

@Composable
fun NeonHomeScreen(onNavigate: (Destination) -> Unit, viewModel: HomeViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { viewModel.refresh() }
    val context = LocalContext.current
    val c = MaterialTheme.colorScheme
    var showFeatures by rememberSaveable { mutableStateOf(false) }
    val dateFormat = DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT)
    LazyVerticalGrid(
        columns = GridCells.Adaptive(150.dp),
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item(span = { GridItemSpan(maxLineSpan) }) {
            val used = state.storage?.usedFraction ?: 0f
            Column(Modifier.fillMaxWidth().padding(vertical = 12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Box(Modifier.size(200.dp), contentAlignment = Alignment.Center) {
                    Canvas(Modifier.fillMaxSize().padding(8.dp)) {
                        val line = Stroke(14.dp.toPx(), cap = StrokeCap.Round)
                        drawArc(c.surfaceContainerHighest, 135f, 270f, false, style = line)
                        drawArc(
                            Brush.linearGradient(listOf(c.primary, c.tertiary), Offset.Zero, Offset(size.width, size.height)),
                            135f, 270f * used, false, style = line,
                        )
                    }
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("${(used * 100).toInt()}%", style = MaterialTheme.typography.displaySmall, fontFamily = FontFamily.Monospace)
                        state.storage?.let {
                            Text(Formatter.formatShortFileSize(context, it.free), color = c.primary, fontFamily = FontFamily.Monospace)
                        }
                    }
                }
                Text(
                    state.storage?.let {
                        stringResource(
                            R.string.home_storage_value,
                            Formatter.formatShortFileSize(context, it.used),
                            Formatter.formatShortFileSize(context, it.total),
                            Formatter.formatShortFileSize(context, it.free),
                        )
                    } ?: stringResource(R.string.home_storage_unknown),
                    style = MaterialTheme.typography.bodySmall,
                    color = c.onSurfaceVariant,
                )
            }
        }
        items(Modules) { d ->
            Column(
                Modifier.neonPanel().clickable(role = Role.Button) { onNavigate(d) }.padding(16.dp).height(84.dp),
                verticalArrangement = Arrangement.SpaceBetween,
            ) {
                Icon(d.icon, contentDescription = null, tint = c.primary, modifier = Modifier.size(30.dp))
                Text(stringResource(d.titleRes), style = MaterialTheme.typography.titleSmall)
            }
        }

        item(span = { GridItemSpan(maxLineSpan) }) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.home_recent), style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                TextButton(onClick = { onNavigate(Destination.History) }) { Text(stringResource(R.string.home_view_all)) }
            }
        }
        if (state.recent.isEmpty()) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                Text(stringResource(R.string.home_recent_empty), style = MaterialTheme.typography.bodySmall, color = c.onSurfaceVariant)
            }
        } else {
            items(state.recent, span = { GridItemSpan(maxLineSpan) }) { entry ->
                Column(Modifier.fillMaxWidth().neonPanel().padding(14.dp)) {
                    Text(activityLabel(entry), style = MaterialTheme.typography.bodyMedium)
                    Text(dateFormat.format(Date(entry.time)), style = MaterialTheme.typography.labelSmall, color = c.primary)
                }
            }
        }

        item(span = { GridItemSpan(maxLineSpan) }) {
            Text(stringResource(R.string.nav_group_soon), style = MaterialTheme.typography.titleMedium)
        }
        items(Destination.entries.filterNot { it.implemented }) { d ->
            Row(
                Modifier.neonPanel().clickable(role = Role.Button) { onNavigate(d) }.padding(14.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(d.icon, contentDescription = null, tint = c.onSurfaceVariant)
                Text(stringResource(d.titleRes), style = MaterialTheme.typography.labelLarge)
            }
        }

        item(span = { GridItemSpan(maxLineSpan) }) {
            val counts = FeatureManifest.countsByStatus()
            Column(Modifier.fillMaxWidth().neonPanel().padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(stringResource(R.string.home_coverage), style = MaterialTheme.typography.titleMedium)
                FeatureStatus.entries.forEach { status ->
                    Text("${stringResource(status.labelRes)}: ${counts[status] ?: 0}")
                }
                TextButton(onClick = { showFeatures = !showFeatures }) {
                    Text(stringResource(if (showFeatures) R.string.home_features_hide else R.string.home_features_show))
                }
            }
        }
        if (showFeatures) {
            items(FeatureManifest.features, key = { it.id }, span = { GridItemSpan(maxLineSpan) }) { feature ->
                Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
                    Text(stringResource(feature.titleRes))
                    Text(stringResource(feature.status.labelRes), style = MaterialTheme.typography.labelSmall, color = c.primary)
                }
            }
        }
    }
}

@Composable
fun NeonDock(current: String?, onNavigate: (Destination) -> Unit) {
    val c = MaterialTheme.colorScheme
    Row(
        Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 40.dp, vertical = 10.dp)
            .neonPanel(active = true).padding(8.dp),
        horizontalArrangement = Arrangement.SpaceEvenly,
    ) {
        listOf(Destination.Home, Destination.Files, Destination.History, Destination.Settings).forEach { d ->
            val selected = current == d.route
            Box(
                Modifier.size(48.dp).clip(CircleShape)
                    .background(if (selected) c.primary.copy(alpha = 0.2f) else Color.Transparent)
                    .clickable(role = Role.Tab) { onNavigate(d) },
                contentAlignment = Alignment.Center,
            ) {
                Icon(d.icon, contentDescription = stringResource(d.titleRes), tint = if (selected) c.primary else c.onSurfaceVariant)
            }
        }
    }
}
