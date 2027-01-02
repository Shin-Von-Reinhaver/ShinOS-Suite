package com.shinmanager.app.ui.home

import androidx.compose.foundation.shape.CornerBasedShape
import androidx.compose.foundation.shape.CutCornerShape
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Brush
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
    val style: Int = 0,
    val corner: Int = 20,
    val columns: Int = 3,
    val labels: Boolean = true,
    val order: List<String> = SectionNames.keys.toList(),
    val hidden: Set<String> = emptySet(),
) {
    fun save(context: Context) = context.getSharedPreferences("shin_ui", Context.MODE_PRIVATE).edit()
        .putInt("accent", accent).putInt("style", style).putInt("corner", corner).putInt("columns", columns)
        .putBoolean("labels", labels).putString("order", order.joinToString(","))
        .putString("hidden", hidden.joinToString(",")).apply()

    companion object {
        fun load(context: Context): UiPrefs {
            val p = context.getSharedPreferences("shin_ui", Context.MODE_PRIVATE)
            val saved = p.getString("order", "").orEmpty().split(",").filter { it in SectionNames }.distinct()
            return UiPrefs(
                style = p.getInt("style", 0).coerceIn(0, 2),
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

val Styles = listOf("Bento", "Cyberpunk", "Minimal")

fun UiPrefs.shape(): CornerBasedShape =
    if (style == 1) CutCornerShape(topStart = corner.dp, bottomEnd = corner.dp) else RoundedCornerShape(corner.dp)

@Composable
private fun Tile(prefs: UiPrefs, modifier: Modifier = Modifier, onClick: (() -> Unit)? = null, content: @Composable ColumnScope.() -> Unit) {
    val c = MaterialTheme.colorScheme
    val shape = prefs.shape()
    val look = when (prefs.style) {
        1 -> Modifier.background(c.surfaceContainerLow).border(1.dp, c.primary.copy(alpha = 0.7f), shape)
        2 -> Modifier.border(1.dp, c.outlineVariant, shape)
        else -> Modifier.background(c.surfaceContainer)
    }
    Column(
        modifier.clip(shape).then(look).then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier).padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        content = content,
    )
}

@Composable
private fun AreaChart(values: List<Int>) {
    val color = MaterialTheme.colorScheme.primary
    Canvas(Modifier.fillMaxWidth().height(110.dp).padding(vertical = 6.dp)) {
        val max = (values.maxOrNull() ?: 0).coerceAtLeast(1)
        val step = size.width / (values.size - 1).coerceAtLeast(1)
        val points = values.mapIndexed { i, v -> Offset(i * step, size.height * (1f - v / max.toFloat())) }
        val line = Path().apply {
            moveTo(points.first().x, points.first().y)
            points.zipWithNext { p, q ->
                val mid = (p.x + q.x) / 2
                cubicTo(mid, p.y, mid, q.y, q.x, q.y)
            }
        }
        val area = Path().apply { addPath(line); lineTo(size.width, size.height); lineTo(0f, size.height); close() }
        drawPath(area, Brush.verticalGradient(listOf(color.copy(alpha = 0.4f), Color.Transparent)))
        drawPath(line, color, style = Stroke(3.dp.toPx(), cap = StrokeCap.Round))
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
            when (id) {
                "storage" -> Row(Modifier.height(IntrinsicSize.Max), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Tile(prefs, Modifier.weight(1.3f).fillMaxHeight()) {
                        Text("Penyimpanan", style = MaterialTheme.typography.labelLarge)
                        Box(Modifier.fillMaxWidth().height(132.dp), contentAlignment = Alignment.Center) {
                            Canvas(Modifier.size(124.dp)) {
                                val ring = Stroke(14.dp.toPx(), cap = StrokeCap.Round)
                                drawArc(c.surfaceContainerHighest, 135f, 270f, false, style = ring)
                                drawArc(c.primary, 135f, 270f * used, false, style = ring)
                            }
                            Text("${(used * 100).toInt()}%", style = MaterialTheme.typography.headlineMedium)
                        }
                    }
                    Column(Modifier.weight(1f).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        listOf("Terpakai" to state.storage?.used, "Sisa" to state.storage?.free).forEach { (label, bytes) ->
                            Tile(prefs, Modifier.fillMaxWidth().weight(1f)) {
                                Text(label, style = MaterialTheme.typography.labelMedium, color = c.onSurfaceVariant)
                                Text(bytes?.let { size(it) } ?: "-", style = MaterialTheme.typography.titleLarge, color = c.primary)
                            }
                        }
                    }
                }
                "chart" -> Tile(prefs, Modifier.fillMaxWidth()) {
                    Text("${state.week.sum()} aktivitas", style = MaterialTheme.typography.titleLarge)
                    AreaChart(state.week)
                    Text("7 hari terakhir", style = MaterialTheme.typography.labelSmall, color = c.onSurfaceVariant)
                }
                "menu" -> Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    val all = Destination.entries.filter { it != Destination.Home }
                    (listOf(all.take(2)) + all.drop(2).chunked(prefs.columns)).forEachIndexed { index, row ->
                        val columns = if (index == 0) 2 else prefs.columns
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            row.forEach { d ->
                                Tile(prefs, Modifier.weight(1f), onClick = { onNavigate(d) }) {
                                    Icon(
                                        d.icon, stringResource(d.titleRes),
                                        Modifier.size(if (index == 0) 36.dp else 24.dp),
                                        tint = if (d.implemented) c.primary else c.outline,
                                    )
                                    if (prefs.labels) Text(stringResource(d.titleRes), style = MaterialTheme.typography.labelMedium, maxLines = 1)
                                }
                            }
                            repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
                        }
                    }
                }
                "recent" -> Tile(prefs, Modifier.fillMaxWidth()) {
                    Text("Aktivitas terbaru", style = MaterialTheme.typography.titleMedium)
                    if (state.recent.isEmpty()) Text("Belum ada aktivitas")
                    state.recent.forEach { Text(activityLabel(it), style = MaterialTheme.typography.bodyMedium) }
                }
            }
        }
    }

    if (editing) ModalBottomSheet(onDismissRequest = { editing = false }) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("Gaya")
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Styles.forEachIndexed { i, name -> FilterChip(prefs.style == i, { onPrefs(prefs.copy(style = i)) }, { Text(name) }) }
            }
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
