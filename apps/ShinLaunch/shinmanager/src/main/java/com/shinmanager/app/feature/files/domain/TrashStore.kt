package com.shinmanager.app.feature.files.domain

import java.io.File
import java.io.IOException
import java.nio.file.Files
import java.nio.file.LinkOption
import java.util.Properties
import java.util.UUID

data class TrashItem(
    val id: String,
    val originalPath: String,
    val name: String,
    val deletedAt: Long,
    val isDirectory: Boolean,
    val sizeBytes: Long,
)

/**
 * Tempat sampah internal berbasis folder: `<root>/<id>/<nama asli>` + `<root>/<id>/meta.properties`.
 * Tidak ada penghapusan otomatis. Memulihkan tidak pernah menimpa: bila nama asli sudah terpakai,
 * hasilnya diberi nomor ("nama (1).ext"); bila folder asal hilang, folder itu dibuat ulang.
 * Murni java.io sehingga bisa diuji di JVM.
 */
class TrashStore(
    private val root: File,
    private val clock: () -> Long = { System.currentTimeMillis() },
    private val newId: () -> String = { UUID.randomUUID().toString() },
) {
    data class Result(val trashed: List<TrashItem>, val failures: List<OpFailure>)

    fun moveToTrash(files: List<File>): Result {
        val trashed = mutableListOf<TrashItem>()
        val failures = mutableListOf<OpFailure>()
        for (file in files) {
            val path = file.toPath()
            if (!Files.exists(path, LinkOption.NOFOLLOW_LINKS)) {
                failures += OpFailure(file.path, FailureReason.NOT_FOUND)
                continue
            }
            if (Files.isSymbolicLink(path)) {
                failures += OpFailure(file.path, FailureReason.SYMLINK_UNSUPPORTED)
                continue
            }
            val isDirectory = file.isDirectory
            val size = if (isDirectory) FolderStatsCalculator.compute(file)?.totalBytes ?: 0L else file.length()
            val id = newId()
            val itemDir = File(root, id)
            if (!itemDir.mkdirs()) {
                failures += OpFailure(file.path, FailureReason.IO_ERROR)
                continue
            }
            val item = TrashItem(id, file.absolutePath, file.name, clock(), isDirectory, size)
            if (!writeMeta(itemDir, item)) {
                itemDir.deleteRecursively()
                failures += OpFailure(file.path, FailureReason.IO_ERROR)
                continue
            }
            val report = FileOperations.move(listOf(file), itemDir, ConflictPolicy.SKIP)
            if (report.succeeded == 1) {
                trashed += item
            } else {
                itemDir.deleteRecursively() // sumber tetap utuh: move hanya menghapus sumber setelah salinan lengkap
                failures += report.failures.firstOrNull() ?: OpFailure(file.path, FailureReason.IO_ERROR)
            }
        }
        return Result(trashed, failures)
    }

    fun list(): List<TrashItem> =
        (root.listFiles() ?: emptyArray())
            .filter { it.isDirectory && !Files.isSymbolicLink(it.toPath()) }
            .mapNotNull { readMeta(it) }
            .sortedWith(compareByDescending<TrashItem> { it.deletedAt }.thenBy { it.id })

    fun restore(ids: List<String>): OpReport {
        var ok = 0
        val failures = mutableListOf<OpFailure>()
        for (id in ids) {
            val itemDir = itemDirOrNull(id)
            val item = itemDir?.let { readMeta(it) }
            if (itemDir == null || item == null) {
                failures += OpFailure(id, FailureReason.NOT_FOUND)
                continue
            }
            val parent = File(item.originalPath).parentFile
            if (parent == null || (!parent.isDirectory && !parent.mkdirs())) {
                failures += OpFailure(item.originalPath, FailureReason.IO_ERROR)
                continue
            }
            val report = FileOperations.move(listOf(File(itemDir, item.name)), parent, ConflictPolicy.KEEP_BOTH)
            if (report.succeeded == 1) {
                itemDir.deleteRecursively()
                ok++
            } else {
                failures += report.failures.firstOrNull() ?: OpFailure(item.originalPath, FailureReason.IO_ERROR)
            }
        }
        return OpReport(ok, 0, failures)
    }

    fun purge(ids: List<String>): OpReport {
        val dirs = ids.mapNotNull { itemDirOrNull(it) }
        val invalid = ids.size - dirs.size
        val report = FileOperations.delete(dirs)
        val extra = List(invalid) { OpFailure("", FailureReason.NOT_FOUND) }
        return report.copy(failures = report.failures + extra)
    }

    /** Mengosongkan semua, termasuk sisa folder yatim tanpa metadata. */
    fun empty(): OpReport =
        FileOperations.delete((root.listFiles() ?: emptyArray()).toList())

    // ---- internal ----

    private fun itemDirOrNull(id: String): File? {
        if (id.isBlank() || id == "." || id == ".." || id.contains('/') || id.contains('\u0000')) return null
        return File(root, id).takeUnless { Files.isSymbolicLink(it.toPath()) }
    }

    private fun isSafeEntryName(name: String): Boolean =
        name.isNotBlank() && name != "." && name != ".." &&
            '/' !in name && '\\' !in name && '\u0000' !in name

    private fun writeMeta(itemDir: File, item: TrashItem): Boolean = try {
        val props = Properties().apply {
            setProperty("name", item.name)
            setProperty("originalPath", item.originalPath)
            setProperty("deletedAt", item.deletedAt.toString())
            setProperty("isDirectory", item.isDirectory.toString())
            setProperty("sizeBytes", item.sizeBytes.toString())
        }
        File(itemDir, META).writer(Charsets.UTF_8).use { props.store(it, null) }
        true
    } catch (e: IOException) {
        false
    }

    private fun readMeta(itemDir: File): TrashItem? = try {
        val props = Properties()
        File(itemDir, META).reader(Charsets.UTF_8).use { props.load(it) }
        val name = props.getProperty("name")
        val original = props.getProperty("originalPath")
        val payload = name?.let { File(itemDir, it) }
        if (
            name == null || original == null || !isSafeEntryName(name) ||
            payload == null || !Files.exists(payload.toPath(), LinkOption.NOFOLLOW_LINKS) ||
            Files.isSymbolicLink(payload.toPath())
        ) {
            null
        } else {
            TrashItem(
                id = itemDir.name,
                originalPath = original,
                name = name,
                deletedAt = props.getProperty("deletedAt")?.toLongOrNull() ?: 0L,
                isDirectory = props.getProperty("isDirectory") == "true",
                sizeBytes = props.getProperty("sizeBytes")?.toLongOrNull() ?: 0L,
            )
        }
    } catch (e: IOException) {
        null
    }

    private companion object {
        const val META = "meta.properties"
    }
}

/** Format penyimpanan bookmark: satu path per baris. Path yang memuat baris baru ditolak. */
object BookmarkCodec {
    fun isValid(path: String): Boolean = path.isNotBlank() && '\n' !in path && '\r' !in path

    fun encode(paths: List<String>): String = paths.filter(::isValid).distinct().joinToString("\n")

    fun decode(raw: String?): List<String> = raw.orEmpty().split('\n').filter(::isValid).distinct()

    fun add(list: List<String>, path: String): List<String> =
        if (isValid(path) && path !in list) list + path else list

    fun remove(list: List<String>, path: String): List<String> = list - path
}
