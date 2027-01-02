package com.shinmanager.app.ui.home

import android.content.Context
import android.text.format.Formatter
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.shinmanager.app.feature.system.activityLabel
import com.shinmanager.app.navigation.Destination

val Accents = listOf(null, Color(0xFF00838F), Color(0xFF7C4DFF), Color(0xFF2962FF), Color(0xFFD81B60), Color(0xFF00875A))
private val SectionNames = mapOf("storage" to "Penyimpanan", "chart" to "Grafik aktivitas", "menu" to "Menu", "recent" to "Aktivitas terbaru")

data class UiPrefs(
    val accent: Int = 0,
    val corner: Int = 20,
    val columns: Int = 3,
    val labels: Boolean = true,
    val order: List<String> = SectionNames.keys.toList(),
    val hidden: Set<String> = emptySet(),
) {
    fun save(context: Context) = context.getSharedPreferences("shin_ui", Context.MODE_PRIVATE).edit()
        .putInt("accent", accent).putInt("corner", corner).putInt("columns", columns)
        .putBoolean("labels", labels).putString("order", order.joinToString(","))
        .putString("hidden", hidden.joinToString(",")).apply()

    companion object {
        fun load(context: Context): UiPrefs {
            val p = context.getSharedPreferences("shin_ui", Context.MODE_PRIVATE)
            val saved = p.getString("order", "").orEmpty().split(",").filter { it in SectionNames }.distinct()
            return UiPrefs(
                accent = p.getInt("accent", 0).coerceIn(Accents.indices),
                corner = p.getInt("corner", 20).coerceIn(0, 32),
                columns = p.getInt("columns", 3).coerceIn(2, 4),
                labels = p.getBoolean("labels", true),
                order = saved + SectionNames.keys.filterNot { it in saved },
                hidden = p.getString("hidden", "").orEmpty().split(",").filter { it in SectionNames }.toSet(),
            )
        }
    }
}

@Composable
private fun Panel(corner: Int, content: @Composable ColumnScope.() -> Unit) {
    Surface(Modifier.fillMaxWidth(), RoundedCornerShape(corner.dp), MaterialTheme.colorScheme.surfaceContainer) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp), content = content)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun Dashboard(
    prefs: UiPrefs,
    onPrefs: (UiPrefs) -> Unit,
    onNavigate: (Destination) -> Unit,
    viewModel: HomeViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { viewModel.refresh() }
    val context = LocalContext.current
    val c = MaterialTheme.colorScheme
    var editing by remember { mutableStateOf(false) }
    val used by animateFloatAsState(state.storage?.usedFraction ?: 0f, label = "storage")
    fun size(bytes: Long) = Formatter.formatShortFileSize(context, bytes)

    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item { TextButton(onClick = { editing = true }) { Text("Atur tampilan") } }
        items(prefs.order.filterNot { it in prefs.hidden }, key = { it }) { id ->
            Panel(prefs.corner) {
                Text(SectionNames.getValue(id), style = MaterialTheme.typography.titleMedium)
                when (id) {
                    "storage" -> Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                        Box(Modifier.size(112.dp), contentAlignment = Alignment.Center) {
                            Canvas(Modifier.fillMaxSize().padding(6.dp)) {
                                val line = Stroke(12.dp.toPx(), cap = StrokeCap.Round)
                                drawArc(c.surfaceContainerHighest, 0f, 360f, false, style = line)
                                drawArc(c.primary, -90f, 360f * used, false, style = line)
                            }
                            Text("${(used * 100).toInt()}%", style = MaterialTheme.typography.titleLarge)
                        }
                        state.storage?.let {
                            Column {
                                Text("Terpakai ${size(it.used)}")
                                Text("Sisa ${size(it.free)}", color = c.primary)
                                Text("Total ${size(it.total)}", color = c.onSurfaceVariant)
                            }
                        } ?: Text("Tidak terbaca")
                    }
                    "chart" -> {
                        val max = (state.week.maxOrNull() ?: 0).coerceAtLeast(1)
                        Row(Modifier.fillMaxWidth().height(120.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.Bottom) {
                            state.week.forEach { count ->
                                Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                                    Text("$count", style = MaterialTheme.typography.labelSmall)
                                    Box(Modifier.fillMaxWidth().height((4 + 90f * count / max).dp).clip(RoundedCornerShape(6.dp)).background(c.primary))
                                }
                            }
                        }
                        Text("7 hari terakhir, paling kanan hari ini", style = MaterialTheme.typography.labelSmall, color = c.onSurfaceVariant)
                    }
                    "menu" -> Destination.entries.filter { it != Destination.Home }.chunked(prefs.columns).forEach { row ->
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            row.forEach { d ->
                                Column(
                                    Modifier.weight(1f).clip(RoundedCornerShape(prefs.corner.dp)).background(c.surfaceContainerHighest)
                                        .clickable { onNavigate(d) }.padding(12.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                ) {
                                    Icon(d.icon, stringResource(d.titleRes), tint = if (d.implemented) c.primary else c.outline)
                                    if (prefs.labels) Text(stringResource(d.titleRes), style = MaterialTheme.typography.labelSmall, maxLines = 1)
                                }
                            }
                            repeat(prefs.columns - row.size) { Spacer(Modifier.weight(1f)) }
                        }
                    }
                    "recent" -> if (state.recent.isEmpty()) Text("Belum ada aktivitas") else state.recent.forEach {
                        Text(activityLabel(it), style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
        }
    }

    if (editing) ModalBottomSheet(onDismissRequest = { editing = false }) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("Warna aksen")
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Accents.forEachIndexed { i, color ->
                    Box(
                        Modifier.size(40.dp).clip(CircleShape).background(color ?: c.outline)
                            .clickable { onPrefs(prefs.copy(accent = i)) },
                        contentAlignment = Alignment.Center,
                    ) { if (prefs.accent == i) Text("✓", color = Color.White) }
                }
            }
            Text("Lengkung sudut: ${prefs.corner}")
            Slider(prefs.corner.toFloat(), { onPrefs(prefs.copy(corner = it.toInt())) }, valueRange = 0f..32f)
            Text("Kolom menu")
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                (2..4).forEach { n -> FilterChip(prefs.columns == n, { onPrefs(prefs.copy(columns = n)) }, { Text("$n") }) }
            }
            FilterChip(prefs.labels, { onPrefs(prefs.copy(labels = !prefs.labels)) }, { Text("Tampilkan label") })
            prefs.order.forEachIndexed { i, id ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Switch(id !in prefs.hidden, { on -> onPrefs(prefs.copy(hidden = if (on) prefs.hidden - id else prefs.hidden + id)) })
                    Text(SectionNames.getValue(id), Modifier.weight(1f).padding(start = 12.dp))
                    TextButton(
                        enabled = i > 0,
                        onClick = { onPrefs(prefs.copy(order = prefs.order.toMutableList().apply { add(i - 1, removeAt(i)) })) },
                    ) { Text("Naik") }
                }
            }
            TextButton(onClick = { onPrefs(UiPrefs()) }) { Text("Kembalikan bawaan") }
        }
    }
}
