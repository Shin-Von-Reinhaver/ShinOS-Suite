package id.shinlaunch.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Refresh
import android.util.Base64
import android.content.Intent
import android.net.Uri
import android.content.pm.PackageManager
import androidx.compose.ui.platform.LocalContext
import rikka.shizuku.Shizuku
import org.json.JSONArray
import org.json.JSONObject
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
    PERCENT("Persentase"), TEXT("Analisis teks"), PASSWORD("Kata sandi"), JSON("JSON"), BASE64("Base64"), SHIZUKU("Shizuku")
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
                Row(
                    Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    ToolTab.values().forEach { item ->
                        FilterChip(
                            selected = selected == item,
                            onClick = { tab = item.name },
                            label = { Text(item.title, maxLines = 1) },
                        )
                    }
                }
                when (selected) {
                    ToolTab.PERCENT -> PercentTool()
                    ToolTab.TEXT -> TextAnalysisTool()
                    ToolTab.PASSWORD -> PasswordTool()
                    ToolTab.JSON -> JsonTool()
                    ToolTab.BASE64 -> Base64Tool()
                    ToolTab.SHIZUKU -> ShizukuTool()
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
    val lines = remember(value) { if (value.isEmpty()) 0 else value.count { it == '\n' } + 1 }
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

@Composable
private fun JsonTool() {
    var source by rememberSaveable { mutableStateOf("") }
    var formatted by rememberSaveable { mutableStateOf("") }
    var error by rememberSaveable { mutableStateOf("") }
    val clipboard = LocalClipboardManager.current
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("JSON formatter & validator", style = MaterialTheme.typography.titleMedium)
        OutlinedTextField(source, { source = it; error = ""; formatted = "" },
            Modifier.fillMaxWidth().heightIn(min = 130.dp), label = { Text("Tempel JSON") }, minLines = 4)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = {
                try {
                    val trimmed = source.trim()
                    require(trimmed.isNotEmpty()) { "JSON masih kosong." }
                    formatted = when (trimmed.first()) {
                        '{' -> JSONObject(trimmed).toString(2)
                        '[' -> JSONArray(trimmed).toString(2)
                        else -> throw IllegalArgumentException("JSON harus berupa object atau array.")
                    }
                    error = ""
                } catch (e: Exception) {
                    error = e.message ?: "Format JSON tidak valid."
                    formatted = ""
                }
            }) { Text("Format & validasi") }
            OutlinedButton(onClick = { source = ""; formatted = ""; error = "" }) { Text("Bersihkan") }
        }
        if (error.isNotEmpty()) Text(error, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
        if (formatted.isNotEmpty()) {
            Surface(color = MaterialTheme.colorScheme.surfaceVariant, shape = RoundedCornerShape(16.dp)) {
                Text(formatted, Modifier.fillMaxWidth().padding(12.dp), style = MaterialTheme.typography.bodySmall)
            }
            OutlinedButton(onClick = { clipboard.setText(AnnotatedString(formatted)) }) {
                Icon(Icons.Default.ContentCopy, null); Spacer(Modifier.width(8.dp)); Text("Salin JSON")
            }
        }
    }
}

@Composable
private fun Base64Tool() {
    var source by rememberSaveable { mutableStateOf("") }
    var result by rememberSaveable { mutableStateOf("") }
    var error by rememberSaveable { mutableStateOf("") }
    val clipboard = LocalClipboardManager.current
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("Encoder & decoder Base64", style = MaterialTheme.typography.titleMedium)
        OutlinedTextField(source, { source = it; result = ""; error = "" },
            Modifier.fillMaxWidth().heightIn(min = 110.dp), label = { Text("Teks atau Base64") }, minLines = 3)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = {
                result = Base64.encodeToString(source.toByteArray(Charsets.UTF_8), Base64.NO_WRAP)
                error = ""
            }, enabled = source.isNotEmpty()) { Text("Encode") }
            OutlinedButton(onClick = {
                try {
                    result = String(Base64.decode(source.trim(), Base64.DEFAULT), Charsets.UTF_8)
                    error = ""
                } catch (_: IllegalArgumentException) {
                    result = ""
                    error = "Input Base64 tidak valid."
                }
            }, enabled = source.isNotBlank()) { Text("Decode") }
        }
        if (error.isNotEmpty()) Text(error, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
        if (result.isNotEmpty()) {
            Surface(color = MaterialTheme.colorScheme.secondaryContainer, shape = RoundedCornerShape(16.dp)) {
                Text(result, Modifier.fillMaxWidth().padding(12.dp), style = MaterialTheme.typography.bodyMedium)
            }
            OutlinedButton(onClick = { clipboard.setText(AnnotatedString(result)) }) {
                Icon(Icons.Default.ContentCopy, null); Spacer(Modifier.width(8.dp)); Text("Salin hasil")
            }
        }
    }
}


private const val SHIZUKU_PERMISSION_REQUEST = 7314

/**
 * Koneksi Shizuku bersifat opsional. Panel ini hanya memeriksa Binder dan meminta izin;
 * tidak menjalankan perintah shell, operasi root, atau layanan jarak jauh.
 */
@Composable
private fun ShizukuTool() {
    val context = LocalContext.current
    var binderAlive by remember { mutableStateOf(Shizuku.pingBinder()) }
    var permissionGranted by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf("") }

    fun refreshPermission() {
        binderAlive = Shizuku.pingBinder()
        permissionGranted = if (binderAlive && !Shizuku.isPreV11()) {
            try {
                Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED
            } catch (_: RuntimeException) {
                false
            }
        } else false
        message = if (!binderAlive) {
            "Server Shizuku belum terhubung."
        } else if (Shizuku.isPreV11()) {
            "Server Shizuku terlalu lama; perbarui server."
        } else if (permissionGranted) {
            "Status izin berhasil diperbarui."
        } else {
            "Izin ShinOS belum diberikan."
        }
    }

    val receivedListener = remember {
        Shizuku.OnBinderReceivedListener {
            binderAlive = true
            refreshPermission()
            message = ""
        }
    }
    val deadListener = remember {
        Shizuku.OnBinderDeadListener {
            binderAlive = false
            permissionGranted = false
            message = "Koneksi Shizuku terputus."
        }
    }
    val permissionListener = remember {
        Shizuku.OnRequestPermissionResultListener { requestCode, grantResult ->
            if (requestCode == SHIZUKU_PERMISSION_REQUEST) {
                permissionGranted = grantResult == PackageManager.PERMISSION_GRANTED
                message = if (permissionGranted) "Izin Shizuku diberikan." else "Izin Shizuku ditolak."
            }
        }
    }

    DisposableEffect(Unit) {
        Shizuku.addBinderReceivedListenerSticky(receivedListener)
        Shizuku.addBinderDeadListener(deadListener)
        Shizuku.addRequestPermissionResultListener(permissionListener)
        refreshPermission()
        onDispose {
            Shizuku.removeBinderReceivedListener(receivedListener)
            Shizuku.removeBinderDeadListener(deadListener)
            Shizuku.removeRequestPermissionResultListener(permissionListener)
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("Bantuan Shizuku / Sui", style = MaterialTheme.typography.titleMedium)
        Text(
            if (binderAlive) "Server Shizuku/Sui terhubung."
            else "Belum terhubung. ShinOS tetap berfungsi tanpa Shizuku.",
            style = MaterialTheme.typography.bodyMedium,
            color = if (binderAlive) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
        )
        OutlinedButton(
            onClick = { refreshPermission() },
            modifier = Modifier.fillMaxWidth(),
        ) {
            Icon(Icons.Default.Refresh, contentDescription = null)
            Spacer(Modifier.width(8.dp))
            Text("Perbarui status koneksi dan izin")
        }

        if (binderAlive && Shizuku.isPreV11()) {
            Text("Versi server ini terlalu lama. Perbarui Shizuku untuk memakai integrasi API modern.")
        } else if (binderAlive) {
            Text(
                if (permissionGranted) "Izin ShinOS: diberikan."
                else "Izin ShinOS: belum diberikan.",
                style = MaterialTheme.typography.bodySmall,
            )
            if (!permissionGranted) {
                Button(
                    onClick = {
                        try {
                            Shizuku.requestPermission(SHIZUKU_PERMISSION_REQUEST)
                        } catch (_: RuntimeException) {
                            message = "Permintaan izin gagal. Periksa kembali koneksi Shizuku."
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                ) { Text("Minta izin Shizuku") }
            }
        } else {
            Text(
                "Pasang dan jalankan Shizuku atau Sui secara terpisah. Pada mode ADB, server perlu dijalankan kembali setelah reboot.",
                style = MaterialTheme.typography.bodySmall,
            )
            OutlinedButton(
                onClick = {
                    runCatching {
                        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://shizuku.rikka.app/download/")))
                    }.onFailure { message = "Tidak dapat membuka halaman unduhan." }
                },
                modifier = Modifier.fillMaxWidth(),
            ) { Text("Panduan dan unduhan Shizuku") }
        }

        if (message.isNotEmpty()) {
            Text(message, color = MaterialTheme.colorScheme.secondary, style = MaterialTheme.typography.bodySmall)
        }
        Text(
            "ShinOS tidak menjalankan perintah atau mengubah sistem dari panel ini. Setiap kemampuan lanjutan harus meminta izin dan persetujuan tersendiri.",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
