package com.shinmanager.app.feature.files.domain

import java.io.BufferedOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.nio.file.Files
import java.util.zip.ZipEntry
import java.util.zip.ZipException
import java.util.zip.ZipFile
import java.util.zip.ZipOutputStream

enum class ArchiveProblem {
    UNSAFE_PATH,
    ENCRYPTED,
    CORRUPT,
    IO_ERROR,
    TOO_MANY_ENTRIES,
    TOO_LARGE,
    NO_SPACE,
    CANCELLED,
    DESTINATION_NOT_EMPTY,
    SYMLINK_SKIPPED,
}

data class ArchiveIssue(val entry: String, val problem: ArchiveProblem)

data class ZipLimits(
    val maxEntries: Int = 50_000,
    val maxTotalBytes: Long = 16L * 1024 * 1024 * 1024,
) {
    init {
        require(maxEntries > 0) { "maxEntries must be positive" }
        require(maxTotalBytes >= 0L) { "maxTotalBytes must not be negative" }
    }
}

data class ZipEntryInfo(val name: String, val isDirectory: Boolean, val size: Long, val compressedSize: Long)

sealed interface ZipListing {
    data class Ok(val entries: List<ZipEntryInfo>) : ZipListing
    data class Failed(val problem: ArchiveProblem) : ZipListing
}

/** [aborted] tidak null berarti proses berhenti sebelum selesai; hasil parsial sudah dibersihkan. */
data class ArchiveReport(
    val files: Int,
    val folders: Int,
    val bytes: Long,
    val issues: List<ArchiveIssue>,
    val aborted: ArchiveProblem? = null,
)

/**
 * ZIP berbasis java.util.zip, tanpa dependensi Android.
 * Perlindungan ekstraksi: path traversal ("../", path absolut, huruf drive, backslash) ditolak dan dilaporkan,
 * tujuan harus folder kosong, batas jumlah entri dan total byte (dihitung dari data yang benar-benar ditulis,
 * bukan hanya header), cek ruang kosong, penulisan lewat berkas sementara, dan pembatalan.
 * ZIP terenkripsi dan format lain (7z, RAR, tar) belum didukung.
 */
object ZipEngine {
    private const val BUFFER_SIZE = 64 * 1024

    fun list(zip: File, limits: ZipLimits = ZipLimits()): ZipListing = try {
        ZipFile(zip).use { zf ->
            val entries = ArrayList<ZipEntryInfo>()
            for (e in zf.entries()) {
                if (entries.size >= limits.maxEntries) return ZipListing.Failed(ArchiveProblem.TOO_MANY_ENTRIES)
                entries += ZipEntryInfo(e.name, e.isDirectory, e.size, e.compressedSize)
            }
            ZipListing.Ok(entries)
        }
    } catch (e: ZipException) {
        ZipListing.Failed(ArchiveProblem.CORRUPT)
    } catch (e: IOException) {
        ZipListing.Failed(ArchiveProblem.IO_ERROR)
    }

    fun extract(
        zip: File,
        destRoot: File,
        limits: ZipLimits = ZipLimits(),
        shouldContinue: () -> Boolean = { true },
    ): ArchiveReport {
        if (!destRoot.isDirectory || !destRoot.list().isNullOrEmpty()) {
            return ArchiveReport(0, 0, 0, emptyList(), ArchiveProblem.DESTINATION_NOT_EMPTY)
        }
        val root = try {
            destRoot.canonicalFile
        } catch (e: IOException) {
            return ArchiveReport(0, 0, 0, emptyList(), ArchiveProblem.IO_ERROR)
        }
        val issues = mutableListOf<ArchiveIssue>()
        var files = 0
        var folders = 0
        var bytes = 0L

        fun abort(problem: ArchiveProblem): ArchiveReport {
            root.listFiles()?.forEach { it.deleteRecursively() }
            return ArchiveReport(0, 0, 0, issues.toList(), problem)
        }

        try {
            ZipFile(zip).use { zf ->
                var count = 0
                var declared = 0L
                for (e in zf.entries()) {
                    count++
                    if (count > limits.maxEntries) return abort(ArchiveProblem.TOO_MANY_ENTRIES)
                    if (!e.isDirectory && e.size > 0) declared += e.size
                }
                if (declared > limits.maxTotalBytes) return abort(ArchiveProblem.TOO_LARGE)
                if (declared > root.usableSpace) return abort(ArchiveProblem.NO_SPACE)

                for (entry in zf.entries()) {
                    if (!shouldContinue()) return abort(ArchiveProblem.CANCELLED)
                    val rel = normalize(entry.name)
                    if (rel == null) {
                        issues += ArchiveIssue(entry.name, ArchiveProblem.UNSAFE_PATH)
                        continue
                    }
                    if (rel.isEmpty()) continue
                    val target = File(root, rel)
                    val canonical = try {
                        target.canonicalFile
                    } catch (e: IOException) {
                        null
                    }
                    if (canonical == null || !canonical.toPath().startsWith(root.toPath())) {
                        issues += ArchiveIssue(entry.name, ArchiveProblem.UNSAFE_PATH)
                        continue
                    }
                    if (entry.isDirectory) {
                        if (target.isDirectory || target.mkdirs()) folders++
                        else issues += ArchiveIssue(entry.name, ArchiveProblem.IO_ERROR)
                        continue
                    }
                    val parent = target.parentFile
                    if (parent == null || !(parent.isDirectory || parent.mkdirs())) {
                        issues += ArchiveIssue(entry.name, ArchiveProblem.IO_ERROR)
                        continue
                    }
                    val finalTarget = if (target.exists()) {
                        FileOperations.uniqueTarget(parent, target.name, false)
                    } else {
                        target
                    }
                    if (finalTarget == null) {
                        issues += ArchiveIssue(entry.name, ArchiveProblem.IO_ERROR)
                        continue
                    }
                    val tmp = try {
                        Files.createTempFile(
                            parent.toPath(),
                            ".${finalTarget.name.take(32)}.",
                            ".shinpart",
                        ).toFile()
                    } catch (e: IOException) {
                        issues += ArchiveIssue(entry.name, ArchiveProblem.IO_ERROR)
                        continue
                    }
                    var written = 0L
                    try {
                        zf.getInputStream(entry).use { input ->
                            tmp.outputStream().use { output ->
                                val buffer = ByteArray(BUFFER_SIZE)
                                while (true) {
                                    val n = input.read(buffer)
                                    if (n < 0) break
                                    written += n
                                    if (bytes + written > limits.maxTotalBytes) {
                                        tmp.delete()
                                        return abort(ArchiveProblem.TOO_LARGE)
                                    }
                                    if (!shouldContinue()) {
                                        tmp.delete()
                                        return abort(ArchiveProblem.CANCELLED)
                                    }
                                    output.write(buffer, 0, n)
                                }
                            }
                        }
                    } catch (e: ZipException) {
                        tmp.delete()
                        val problem = if (e.message.orEmpty().contains("encrypted", ignoreCase = true)) {
                            ArchiveProblem.ENCRYPTED
                        } else {
                            ArchiveProblem.CORRUPT
                        }
                        issues += ArchiveIssue(entry.name, problem)
                        continue
                    } catch (e: IOException) {
                        tmp.delete()
                        issues += ArchiveIssue(entry.name, ArchiveProblem.IO_ERROR)
                        continue
                    }
                    val moved = try {
                        Files.move(tmp.toPath(), finalTarget.toPath())
                        true
                    } catch (e: IOException) {
                        false
                    }
                    if (moved) {
                        if (entry.time > 0) finalTarget.setLastModified(entry.time)
                        files++
                        bytes += written
                    } else {
                        tmp.delete()
                        issues += ArchiveIssue(entry.name, ArchiveProblem.IO_ERROR)
                    }
                }
            }
        } catch (e: ZipException) {
            return abort(ArchiveProblem.CORRUPT)
        } catch (e: IOException) {
            return abort(ArchiveProblem.IO_ERROR)
        }
        return ArchiveReport(files, folders, bytes, issues, null)
    }

    /** Membuat ZIP dari file/folder. [outZip] tidak boleh sudah ada. Symlink dilewati dan dilaporkan. */
    fun create(
        sources: List<File>,
        outZip: File,
        shouldContinue: () -> Boolean = { true },
    ): ArchiveReport {
        if (outZip.exists() || sources.isEmpty()) {
            return ArchiveReport(0, 0, 0, emptyList(), ArchiveProblem.DESTINATION_NOT_EMPTY)
        }
        val parent = outZip.parentFile ?: return ArchiveReport(0, 0, 0, emptyList(), ArchiveProblem.IO_ERROR)
        val tmp = try {
            Files.createTempFile(
                parent.toPath(),
                ".${outZip.name.take(32)}.",
                ".shinpart",
            ).toFile()
        } catch (e: IOException) {
            return ArchiveReport(0, 0, 0, emptyList(), ArchiveProblem.IO_ERROR)
        }
        val issues = mutableListOf<ArchiveIssue>()
        var files = 0
        var folders = 0
        var bytes = 0L
        var aborted: ArchiveProblem? = null
        val skipPaths = try {
            setOf(tmp.canonicalPath, outZip.canonicalPath)
        } catch (e: IOException) {
            return ArchiveReport(0, 0, 0, emptyList(), ArchiveProblem.IO_ERROR)
        }

        try {
            ZipOutputStream(BufferedOutputStream(FileOutputStream(tmp))).use { zos ->
                fun add(file: File, name: String): ArchiveProblem? {
                    if (!shouldContinue()) return ArchiveProblem.CANCELLED
                    if (Files.isSymbolicLink(file.toPath())) {
                        issues += ArchiveIssue(name, ArchiveProblem.SYMLINK_SKIPPED)
                        return null
                    }
                    if (file.canonicalPath in skipPaths) return null
                    if (file.isDirectory) {
                        zos.putNextEntry(ZipEntry("$name/").also { it.time = file.lastModified() })
                        zos.closeEntry()
                        folders++
                        val children = file.listFiles() ?: return ArchiveProblem.IO_ERROR
                        for (child in children.sortedBy { it.name }) {
                            val problem = add(child, "$name/${child.name}")
                            if (problem != null) return problem
                        }
                    } else {
                        zos.putNextEntry(ZipEntry(name).also { it.time = file.lastModified() })
                        file.inputStream().use { input ->
                            val buffer = ByteArray(BUFFER_SIZE)
                            while (true) {
                                val n = input.read(buffer)
                                if (n < 0) break
                                if (!shouldContinue()) return ArchiveProblem.CANCELLED
                                zos.write(buffer, 0, n)
                                bytes += n
                            }
                        }
                        zos.closeEntry()
                        files++
                    }
                    return null
                }
                for (source in sources) {
                    aborted = add(source, source.name)
                    if (aborted != null) break
                }
            }
        } catch (e: IOException) {
            aborted = aborted ?: ArchiveProblem.IO_ERROR
        }
        if (aborted == null) {
            try {
                Files.move(tmp.toPath(), outZip.toPath())
            } catch (e: IOException) {
                aborted = ArchiveProblem.IO_ERROR
            }
        }
        if (aborted != null) {
            tmp.delete()
            return ArchiveReport(0, 0, 0, issues.toList(), aborted)
        }
        return ArchiveReport(files, folders, bytes, issues, null)
    }

    /** null = tidak aman; "" = diabaikan (mis. "./"); selain itu path relatif yang sudah dinormalkan. */
    private fun normalize(raw: String): String? {
        val name = raw.replace('\\', '/')
        if (name.isEmpty() || name.startsWith("/") || name.contains('\u0000')) return null
        if (name.length >= 2 && name[1] == ':' && name[0].isLetter()) return null
        val parts = name.split('/')
        if (parts.any { it == ".." }) return null
        return parts.filter { it.isNotEmpty() && it != "." }.joinToString("/")
    }
}
