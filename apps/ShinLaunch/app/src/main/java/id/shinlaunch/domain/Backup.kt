package id.shinlaunch.domain

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** Isi file backup. Sengaja tidak ada kredensial, token, atau data akun. */
@Serializable
data class BackupFile(
    val format: String = FORMAT,
    val version: Int = CURRENT_VERSION,
    val createdAt: Long,
    val settings: Map<String, String>,
    val cards: String,
    val layout: HomeLayout,
    val tasks: List<TaskItem>,
    val widgets: List<WidgetBackup> = emptyList(),
) {
    companion object {
        const val FORMAT = "shinlaunch-backup"
        const val CURRENT_VERSION = 1
    }
}

sealed interface BackupResult {
    data class Ok(val backup: BackupFile) : BackupResult
    data class Invalid(val reason: String) : BackupResult
}

object BackupCodec {
    // Reject hostile or accidentally enormous imports before JSON parsing allocates
    // the full object graph. Collection caps also bound post-parse restore work.
    private const val MAX_BACKUP_CHARS = 10 * 1024 * 1024
    private const val MAX_LAYOUT_ITEMS = 5_000
    private const val MAX_TASKS = 10_000
    private const val MAX_WIDGETS = 500
    private const val MAX_SETTINGS = 256
    private const val MAX_FOLDER_CHILDREN = 500
    private const val MAX_TEXT_FIELD_LENGTH = 4_096

    private val json = Json { prettyPrint = true; ignoreUnknownKeys = true; encodeDefaults = true }

    fun encode(b: BackupFile): String = json.encodeToString(BackupFile.serializer(), b)

    /** Validasi format, versi, ukuran input, dan struktur. Tidak pernah melempar exception. */
    fun decode(text: String): BackupResult {
        if (text.isBlank()) return BackupResult.Invalid("File kosong")
        if (text.length > MAX_BACKUP_CHARS) return BackupResult.Invalid("Ukuran backup melebihi batas 10 Mi karakter")
        val b = try {
            json.decodeFromString(BackupFile.serializer(), text)
        } catch (_: Exception) {
            return BackupResult.Invalid("File backup rusak atau bukan backup ShinLaunch")
        }
        if (b.format != BackupFile.FORMAT) return BackupResult.Invalid("Format file tidak dikenali")
        if (b.version > BackupFile.CURRENT_VERSION) return BackupResult.Invalid("Backup dibuat oleh versi ShinLaunch yang lebih baru (v${b.version})")
        if (b.version < 1) return BackupResult.Invalid("Versi backup tidak valid")
        if (b.layout.pageCount !in 1..100) return BackupResult.Invalid("Jumlah halaman backup tidak valid")
        if (b.layout.items.size > MAX_LAYOUT_ITEMS) return BackupResult.Invalid("Terlalu banyak item pada layout backup")
        if (b.tasks.size > MAX_TASKS) return BackupResult.Invalid("Terlalu banyak tugas pada backup")
        if (b.widgets.size > MAX_WIDGETS) return BackupResult.Invalid("Terlalu banyak widget pada backup")
        if (b.settings.size > MAX_SETTINGS || b.settings.any { (key, value) ->
                key.isBlank() || key.length > 128 || value.length > MAX_TEXT_FIELD_LENGTH
            }) return BackupResult.Invalid("Pengaturan backup tidak valid")
        if (b.cards.length > MAX_TEXT_FIELD_LENGTH) return BackupResult.Invalid("Data kartu backup terlalu besar")
        if (b.tasks.any { it.id.isBlank() || it.id.length > 128 || it.title.length > MAX_TEXT_FIELD_LENGTH }) {
            return BackupResult.Invalid("Data tugas backup tidak valid")
        }
        if (b.layout.items.any { item ->
                item.id.isBlank() || item.id.length > 128 ||
                    (item.component?.length ?: 0) > 512 ||
                    (item.label?.length ?: 0) > MAX_TEXT_FIELD_LENGTH ||
                    item.children.size > MAX_FOLDER_CHILDREN ||
                    item.children.any { it.isBlank() || it.length > 512 } ||
                    item.page < -1 || item.page >= b.layout.pageCount ||
                    item.row !in 0..100 || item.col !in 0..100 ||
                    item.spanRows !in 1..100 || item.spanCols !in 1..100
            }) return BackupResult.Invalid("Item layout backup tidak valid")
        if (b.widgets.any { it.provider.isBlank() || it.provider.length > 512 ||
                it.slot !in setOf("HOME", "PANEL", "WEATHER") ||
                it.page !in 0..100 || it.row !in 0..100 || it.col !in 0..100 ||
                it.spanCols !in 1..100 || it.spanRows !in 1..100 ||
                it.heightDp !in 1..10_000
            }) return BackupResult.Invalid("Data widget backup tidak valid")
        return BackupResult.Ok(b)
    }
}
