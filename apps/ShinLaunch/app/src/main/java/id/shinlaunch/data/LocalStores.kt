package id.shinlaunch.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import id.shinlaunch.domain.CardConfig
import id.shinlaunch.domain.HomeLayout
import id.shinlaunch.domain.LauncherSettings
import id.shinlaunch.domain.PanelCards
import id.shinlaunch.domain.SettingsCodec
import id.shinlaunch.domain.TaskItem
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.KSerializer
import kotlinx.serialization.SerializationException
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import java.io.File
import java.io.FileOutputStream
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.io.IOException

private val Context.settingsDataStore: DataStore<Preferences> by preferencesDataStore(name = "shinlaunch_settings")

/** Pengaturan kecil (DataStore). Semua nilai disimpan sebagai string agar identik dengan format backup. */
class SettingsStore(private val context: Context) {
    private val cardsKey = stringPreferencesKey("cards")

    private fun Preferences.toStringMap(): Map<String, String> =
        asMap().entries.associate { it.key.name to it.value.toString() }

    val settings: Flow<LauncherSettings> =
        context.settingsDataStore.data.map { SettingsCodec.fromMap(it.toStringMap()) }

    val cards: Flow<List<CardConfig>> =
        context.settingsDataStore.data.map { PanelCards.decode(it[cardsKey]) }

    suspend fun update(transform: (LauncherSettings) -> LauncherSettings) {
        context.settingsDataStore.edit { prefs ->
            val updated = transform(SettingsCodec.fromMap(prefs.toStringMap()))
            for ((k, v) in SettingsCodec.toMap(updated)) prefs[stringPreferencesKey(k)] = v
        }
    }

    suspend fun setCards(cards: List<CardConfig>) {
        context.settingsDataStore.edit { it[cardsKey] = PanelCards.encode(cards) }
    }

    /** Mengganti seluruh pengaturan dan urutan kartu (restore / reset). */
    suspend fun replaceAll(settings: LauncherSettings, cards: List<CardConfig>) {
        context.settingsDataStore.edit { prefs ->
            prefs.clear()
            for ((k, v) in SettingsCodec.toMap(settings)) prefs[stringPreferencesKey(k)] = v
            prefs[cardsKey] = PanelCards.encode(cards)
        }
    }
}

/**
 * Replaces [destination] with [temporary] without deleting the previous file first.
 * Both files must be on the same filesystem. A failed move leaves the old file intact.
 */
internal fun replaceFilePreservingOriginal(temporary: File, destination: File) {
    try {
        Files.move(
            temporary.toPath(),
            destination.toPath(),
            StandardCopyOption.ATOMIC_MOVE,
            StandardCopyOption.REPLACE_EXISTING,
        )
    } catch (_: AtomicMoveNotSupportedException) {
        Files.move(
            temporary.toPath(),
            destination.toPath(),
            StandardCopyOption.REPLACE_EXISTING,
        )
    }
}

internal fun quarantineCorruptFile(file: File) {
    val parent = file.absoluteFile.parentFile ?: throw IOException("Direktori file rusak tidak valid")
    val backup = Files.createTempFile(parent.toPath(), file.name + ".corrupt.", ".bak").toFile()
    try {
        replaceFilePreservingOriginal(file, backup)
    } catch (error: Exception) {
        backup.delete()
        throw error
    }
}

/** Data terstruktur sebagai file JSON dengan penulisan atomik (tulis ke file sementara lalu rename). */
class JsonFileStore<T>(
    private val file: File,
    private val serializer: KSerializer<T>,
    private val default: () -> T,
) {
    private val mutex = Mutex()
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    /** File rusak tidak membuat aplikasi crash: dipindah ke .corrupt lalu kembali ke default. */
    suspend fun read(): T = mutex.withLock {
        if (!file.exists()) return default()

        // I/O failures are not evidence of corrupt content. Propagate them so a
        // transient storage problem never moves an otherwise valid settings file.
        val content = file.readText()
        try {
            json.decodeFromString(serializer, content)
        } catch (_: SerializationException) {
            // Reserve a unique same-directory backup so an earlier corrupt copy is never overwritten.
            // If quarantine fails, propagate the I/O error instead of silently rereading the same bad file.
            quarantineCorruptFile(file)
            default()
        }
    }

    suspend fun write(value: T) = mutex.withLock {
        val parent = file.absoluteFile.parentFile ?: throw IOException("Direktori penyimpanan tidak valid")
        if (!parent.exists() && !parent.mkdirs()) throw IOException("Tidak dapat membuat direktori penyimpanan")
        val prefix = file.name.take(32).padEnd(3, '_') + "."
        val tmp = Files.createTempFile(parent.toPath(), prefix, ".tmp").toFile()
        try {
            val bytes = json.encodeToString(serializer, value).toByteArray(Charsets.UTF_8)
            FileOutputStream(tmp).use { output ->
                output.write(bytes)
                output.fd.sync()
            }
            replaceFilePreservingOriginal(tmp, file)
        } finally {
            // Unique same-directory temporary files prevent separate store instances from clobbering each other.
            if (tmp.exists()) tmp.delete()
        }
    }
}

class LocalStores(context: Context) {
    val settings = SettingsStore(context)
    val layout = JsonFileStore(File(context.filesDir, "layout.json"), HomeLayout.serializer()) { HomeLayout() }
    val tasks = JsonFileStore(File(context.filesDir, "tasks.json"), ListSerializer(TaskItem.serializer())) { emptyList() }
    val widgets = JsonFileStore(File(context.filesDir, "widgets.json"), ListSerializer(WidgetEntry.serializer())) { emptyList() }
}

@kotlinx.serialization.Serializable
data class WidgetEntry(
    val appWidgetId: Int,
    val provider: String,
    val heightDp: Int = 160,
    /** "PANEL" = kartu Widget, "WEATHER" = kartu Cuaca. Widget di grid Home disimpan di layout, bukan di sini. */
    val slot: String = "PANEL",
)
