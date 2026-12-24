package id.shinlaunch.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Calculate
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Password
import androidx.compose.material.icons.filled.TextFields
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import java.security.SecureRandom
import kotlin.math.roundToInt

private enum class ToolTab(val title: String) {
    PERCENT("Persentase"), TEXT("Analisis teks"), PASSWORD("Kata sandi")
}

/** Hub utilitas native ShinOS: bekerja lokal, tanpa WebView atau koneksi jaringan. */
@Composable
fun ShinToolsHub(onDismiss: () -> Unit) {
    var tab by rememberSaveable { mutableStateOf(ToolTab.PERCENT.name) }
    val selected = ToolTab.valueOf(tab)
    Dialog(onDismissRequest = onDismiss) {
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(28.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 6.dp,
        ) {
            Column(
                Modifier.fillMaxWidth().heightIn(max = 640.dp)
                    .verticalScroll(rememberScrollState()).padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Column(Modifier.weight(1f)) {
                        Text("ShinTools", style = MaterialTheme.typography.headlineSmall)
                        Text("Utilitas cepat • diproses di perangkat", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    TextButton(onClick = onDismiss) { Text("Tutup") }
                }
                SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                    ToolTab.entries.forEachIndexed { index, item ->
                        SegmentedButton(
                            selected = selected == item,
                            onClick = { tab = item.name },
                            shape = SegmentedButtonDefaults.itemShape(index, ToolTab.entries.size),
                            label = { Text(item.title, maxLines = 1) },
                        )
                    }
                }
                when (selected) {
                    ToolTab.PERCENT -> PercentTool()
                    ToolTab.TEXT -> TextAnalysisTool()
                    ToolTab.PASSWORD -> PasswordTool()
                }
                Text(
                    "Privasi: input tidak dikirim ke server dan tidak disimpan otomatis.",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun PercentTool() {
    var amount by rememberSaveable { mutableStateOf("100000") }
    var percent by rememberSaveable { mutableStateOf("15") }
    val base = amount.toDoubleOrNull()
    val rate = percent.toDoubleOrNull()
    val result = if (base != null && rate != null) base * rate / 100.0 else null
    val clipboard = LocalClipboardManager.current
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("Hitung persentase", style = MaterialTheme.typography.titleMedium)
        OutlinedTextField(amount, { amount = it }, Modifier.fillMaxWidth(), label = { Text("Nilai awal") }, singleLine = true)
        OutlinedTextField(percent, { percent = it }, Modifier.fillMaxWidth(), label = { Text("Persentase (%)") }, singleLine = true)
        Surface(color = MaterialTheme.colorScheme.secondaryContainer, shape = RoundedCornerShape(18.dp)) {
            Column(Modifier.fillMaxWidth().padding(16.dp)) {
                Text("Hasil persentase", style = MaterialTheme.typography.labelMedium)
                Text(result?.let { "%,.2f".format(it) } ?: "Masukkan angka yang valid", style = MaterialTheme.typography.headlineSmall)
                if (result != null) Text("Total setelah ditambahkan: %,.2f".format(base!! + result))
            }
        }
        if (result != null) OutlinedButton(onClick = { clipboard.setText(AnnotatedString(result.toString())) }) {
            Icon(Icons.Default.ContentCopy, null); Spacer(Modifier.width(8.dp)); Text("Salin hasil")
        }
    }
}

@Composable
private fun TextAnalysisTool() {
    var value by rememberSaveable { mutableStateOf("") }
    val words = remember(value) { Regex("\\S+").findAll(value).count() }
    val lines = remember(value) { if (value.isEmpty()) 0 else value.count { it == '\\n' } + 1 }
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("Analisis teks", style = MaterialTheme.typography.titleMedium)
        OutlinedTextField(value, { value = it }, Modifier.fillMaxWidth().heightIn(min = 120.dp), label = { Text("Tempel atau ketik teks") })
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            StatTile("Karakter", value.length.toString(), Modifier.weight(1f))
            StatTile("Kata", words.toString(), Modifier.weight(1f))
            StatTile("Baris", lines.toString(), Modifier.weight(1f))
        }
    }
}

@Composable
private fun StatTile(label: String, value: String, modifier: Modifier = Modifier) {
    Surface(modifier, color = MaterialTheme.colorScheme.surfaceVariant, shape = RoundedCornerShape(16.dp)) {
        Column(Modifier.padding(12.dp)) {
            Text(value, style = MaterialTheme.typography.titleLarge)
            Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun PasswordTool() {
    var length by rememberSaveable { mutableIntStateOf(18) }
    var generated by rememberSaveable { mutableStateOf("") }
    val clipboard = LocalClipboardManager.current
    val chars = "ABCDEFGHJKLMNPQRSTUVWXYZabcdefghijkmnopqrstuvwxyz23456789!@#$%&*+-_"
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("Generator kata sandi", style = MaterialTheme.typography.titleMedium)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("Panjang")
            Text("$length karakter", color = MaterialTheme.colorScheme.primary)
        }
        Slider(value = length.toFloat(), onValueChange = { length = it.roundToInt() }, valueRange = 8f..48f, steps = 39)
        OutlinedButton(
            onClick = { val random = SecureRandom(); generated = buildString { repeat(length) { append(chars[random.nextInt(chars.length)]) } } },
            modifier = Modifier.fillMaxWidth(),
        ) { Icon(Icons.Default.Refresh, null); Spacer(Modifier.width(8.dp)); Text("Buat kata sandi") }
        if (generated.isNotEmpty()) {
            Surface(color = MaterialTheme.colorScheme.secondaryContainer, shape = RoundedCornerShape(16.dp)) {
                Text(generated, Modifier.fillMaxWidth().padding(14.dp), style = MaterialTheme.typography.titleMedium)
            }
            OutlinedButton(onClick = { clipboard.setText(AnnotatedString(generated)) }, modifier = Modifier.fillMaxWidth()) {
                Icon(Icons.Default.ContentCopy, null); Spacer(Modifier.width(8.dp)); Text("Salin kata sandi")
            }
        }
    }
}
