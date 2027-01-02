package com.shinmanager.app.feature.files

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Pilihan latar ShinFile; null = mengikuti tema aplikasi. */
val FileBackgrounds: List<Pair<String, Color?>> = listOf(
    "Ikuti tema" to null, "Putih" to Color(0xFFFFFFFF), "Lavender" to Color(0xFFE9E6FA), "Mint" to Color(0xFFE0F4EC),
    "Abu gelap" to Color(0xFF202127), "Navy" to Color(0xFF121528), "Hitam" to Color(0xFF000000),
)

/** Warna teks dan ikon dipilih dari kecerahan latar, jadi tidak ada teks putih di latar putih. */
@Composable
fun FileSkinTheme(background: Color?, content: @Composable () -> Unit) {
    val base = MaterialTheme.colorScheme
    val bg = background ?: base.background
    val light = bg.luminance() > 0.18f
    val ink = if (light) Color(0xFF161A2E) else Color(0xFFF4F5FF)
    val card = ink.copy(alpha = if (light) 0.05f else 0.08f)
    val solid = Color(
        red = card.red * card.alpha + bg.red * (1 - card.alpha),
        green = card.green * card.alpha + bg.green * (1 - card.alpha),
        blue = card.blue * card.alpha + bg.blue * (1 - card.alpha),
    )
    val accent = if (light) Color(0xFF4E46C8) else Color(0xFFA9A4FF)
    val scheme = (if (light) lightColorScheme() else darkColorScheme()).copy(
        primary = accent, onPrimary = if (light) Color.White else Color(0xFF161A2E),
        background = bg, onBackground = ink, surface = bg, onSurface = ink,
        onSurfaceVariant = ink.copy(alpha = 0.72f), surfaceVariant = solid,
        surfaceContainer = solid, surfaceContainerHigh = solid, surfaceContainerHighest = solid, surfaceContainerLow = solid,
        primaryContainer = solid, onPrimaryContainer = ink, secondaryContainer = solid, onSecondaryContainer = ink, outlineVariant = ink.copy(alpha = 0.14f),
    )
    MaterialTheme(scheme, MaterialTheme.shapes, MaterialTheme.typography, content)
}

/** Lencana jenis berkas ala pengelola arsip. */
@Composable
fun FileBadge(name: String, isDirectory: Boolean) {
    val ext = name.substringAfterLast('.', "").lowercase()
    val (label, color) = when {
        isDirectory -> "DIR" to Color(0xFFFFD479)
        ext in setOf("zip", "rar", "7z", "tar", "gz") -> "ZIP" to Color(0xFFC5B8FF)
        ext == "apk" -> "APK" to Color(0xFF9EE6B8)
        ext in setOf("jpg", "jpeg", "png", "webp", "gif") -> "IMG" to Color(0xFF9ED8FF)
        ext in setOf("mp3", "wav", "ogg", "m4a", "flac") -> "AUD" to Color(0xFFFFC2E2)
        ext in setOf("mp4", "mkv", "webm", "avi") -> "VID" to Color(0xFFFFB38A)
        else -> ext.take(3).uppercase().ifEmpty { "FILE" } to Color(0xFFD6DAE8)
    }
    Box(Modifier.size(44.dp).background(color, RoundedCornerShape(14.dp)), contentAlignment = Alignment.Center) {
        Text(label, color = Color(0xFF14162B), fontSize = 11.sp, maxLines = 1)
    }
}

/** Bingkai File Manager: pilihan latar tersimpan, teks dan ikon mengikuti kecerahannya. */
@Composable
fun SkinnedFiles(modifier: Modifier, content: @Composable () -> Unit) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val prefs = remember { context.getSharedPreferences("shin_files_skin", android.content.Context.MODE_PRIVATE) }
    var skin by remember { mutableIntStateOf(prefs.getInt("bg", 0).coerceIn(FileBackgrounds.indices)) }
    var menu by remember { mutableStateOf(false) }
    FileSkinTheme(FileBackgrounds[skin].second) {
        Surface(modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            Column {
                Box(Modifier.align(Alignment.End)) {
                    TextButton({ menu = true }) { Text("Latar: ${FileBackgrounds[skin].first}") }
                    DropdownMenu(menu, { menu = false }) {
                        FileBackgrounds.forEachIndexed { i, (label, _) ->
                            DropdownMenuItem({ Text(label) }, { skin = i; menu = false; prefs.edit().putInt("bg", i).apply() })
                        }
                    }
                }
                Box(Modifier.weight(1f)) { content() }
            }
        }
    }
}
