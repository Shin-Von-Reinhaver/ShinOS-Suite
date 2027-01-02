package id.shinlaunch.ui

import android.app.ActivityManager
import android.os.BatteryManager
import android.os.Environment
import android.os.StatFs
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

/** Palet kaca lembut, terang dan gelap. Warna aksen tetap pilihan pengguna. */
@Composable
fun NeoTheme(content: @Composable () -> Unit) {
    val dark = LocalShin.current.dark
    val card = if (dark) Color(0xFF232740) else Color(0xFFF8F9FE)
    val ink = if (dark) Color(0xFFF0F2FF) else Color(0xFF1D2240)
    val scheme = MaterialTheme.colorScheme.copy(
        background = if (dark) Color(0xFF15182C) else Color(0xFFE6E8F6),
        surface = card, surfaceContainerLow = card, surfaceContainer = card,
        surfaceContainerHigh = if (dark) Color(0xFF2E3352) else Color(0xFFE3E5F4),
        onBackground = ink, onSurface = ink,
        onSurfaceVariant = if (dark) Color(0xFFB3B9DA) else Color(0xFF4B5275),
    )
    MaterialTheme(scheme, MaterialTheme.shapes, MaterialTheme.typography, content)
}

@Composable
fun glassBrush(): Brush = Brush.linearGradient(
    if (LocalShin.current.dark) listOf(Color(0xFF121528), Color(0xFF1E1A3B), Color(0xFF102630))
    else listOf(Color(0xFFE8EDF6), Color(0xFFDCD6F5), Color(0xFFD5EBF3)),
)

@Composable
fun NeoCard(modifier: Modifier = Modifier, tint: Color = MaterialTheme.colorScheme.primary, onClick: (() -> Unit)? = null, content: @Composable ColumnScope.() -> Unit) {
    val shape = MaterialTheme.shapes.large
    val dark = LocalShin.current.dark
    Column(
        modifier.clip(shape)
            .background(MaterialTheme.colorScheme.surface.copy(alpha = if (dark) 0.55f else 0.68f))
            .background(Brush.linearGradient(listOf(tint.copy(alpha = 0.16f), Color.Transparent)))
            .border(1.dp, Color.White.copy(alpha = if (dark) 0.16f else 0.95f), shape)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        content = content,
    )
}

@Composable
fun NeoTile(title: String, subtitle: String, icon: ImageVector, tint: Color, modifier: Modifier = Modifier, onClick: () -> Unit) {
    NeoCard(modifier, tint, onClick) {
        Box(Modifier.size(42.dp).clip(RoundedCornerShape(14.dp)).background(tint.copy(alpha = 0.22f)), contentAlignment = Alignment.Center) {
            Icon(icon, contentDescription = null, tint = tint)
        }
        Text(title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, minLines = 2, maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun Ring(label: String, fraction: Float, color: Color, modifier: Modifier) {
    val track = MaterialTheme.colorScheme.surfaceContainerHigh
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Box(Modifier.size(76.dp), contentAlignment = Alignment.Center) {
            Canvas(Modifier.fillMaxSize().padding(5.dp)) {
                val line = Stroke(9.dp.toPx(), cap = StrokeCap.Round)
                drawArc(track, 135f, 270f, false, style = line)
                drawArc(color, 135f, 270f * fraction.coerceIn(0f, 1f), false, style = line)
            }
            Text("${(fraction * 100).toInt()}%", style = MaterialTheme.typography.titleSmall)
        }
        Text(label, style = MaterialTheme.typography.labelMedium)
    }
}

/** Baterai, penyimpanan, dan RAM dari data perangkat; dibaca ulang tiap [tick] berubah. */
@Composable
fun NeoDeviceRings(tick: Long) {
    val context = LocalContext.current
    val values = remember(tick) {
        val battery = context.getSystemService(BatteryManager::class.java)?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY) ?: 0
        val disk = StatFs(Environment.getDataDirectory().path)
        val memory = ActivityManager.MemoryInfo().also { context.getSystemService(ActivityManager::class.java)?.getMemoryInfo(it) }
        listOf(
            battery / 100f,
            1f - disk.availableBytes.toFloat() / disk.totalBytes.coerceAtLeast(1),
            1f - memory.availMem.toFloat() / memory.totalMem.coerceAtLeast(1),
        )
    }
    NeoCard(Modifier.fillMaxWidth()) {
        Text("Perangkat", style = MaterialTheme.typography.titleMedium)
        Row {
            Ring("Baterai", values[0], Color(0xFF4ADE80), Modifier.weight(1f))
            Ring("Penyimpanan", values[1], MaterialTheme.colorScheme.primary, Modifier.weight(1f))
            Ring("RAM", values[2], Color(0xFFC084FC), Modifier.weight(1f))
        }
    }
}
