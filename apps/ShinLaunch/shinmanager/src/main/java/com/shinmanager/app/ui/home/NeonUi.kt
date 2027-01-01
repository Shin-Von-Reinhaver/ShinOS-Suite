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
import com.shinmanager.app.navigation.Destination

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
