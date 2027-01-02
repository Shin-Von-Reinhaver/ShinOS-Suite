package id.shinlaunch.ui

import androidx.compose.material3.OutlinedTextField
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import android.appwidget.AppWidgetProviderInfo
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import id.shinlaunch.LauncherViewModel
import id.shinlaunch.domain.WidgetSuggest

private class PickEntry(val info: AppWidgetProviderInfo, val label: String, val pkg: String, val weather: Boolean)

/**
 * Daftar widget yang dipasang di perangkat (semua aplikasi, termasuk aplikasi cuaca).
 * Untuk kartu Cuaca, widget bernuansa cuaca ditampilkan lebih dulu.
 */
@Composable
fun WidgetPickerDialog(vm: LauncherViewModel, weatherFirst: Boolean, onPick: (AppWidgetProviderInfo) -> Unit, onDismiss: () -> Unit) {
    val entries = remember {
        vm.widgetController.providers().map {
            val label = vm.widgetController.label(it)
            PickEntry(it, label, it.provider.packageName, WidgetSuggest.isWeather(label, it.provider.packageName))
        }.let { list -> if (weatherFirst) list.sortedByDescending { it.weather } else list }
    }
    var query by remember { mutableStateOf("") }
    val shown = entries.filter { it.label.contains(query, ignoreCase = true) || it.pkg.contains(query, ignoreCase = true) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (weatherFirst) "Pilih widget cuaca" else "Pilih widget") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(query, { query = it }, Modifier.fillMaxWidth(), singleLine = true, label = { Text("Cari widget") })
                if (shown.isEmpty()) Text("Tidak ada widget yang cocok.")
                else LazyColumn(Modifier.heightIn(max = 360.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(shown.size) { i ->
                        val e = shown[i]
                        ShinGroup {
                            Column(Modifier.fillMaxWidth().clickable { onPick(e.info) }.padding(horizontal = 14.dp, vertical = 4.dp)) {
                                Text(e.label, style = MaterialTheme.typography.bodyLarge)
                                Text(
                                    if (weatherFirst && e.weather) "${e.pkg} • disarankan" else e.pkg,
                                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onDismiss) { Text("Batal") } },
    )
}
