package com.shinmanager.app.feature.files.domain

import java.io.File
import java.io.IOException
import java.nio.file.Files
import java.security.MessageDigest
import java.util.PriorityQueue
import java.util.regex.PatternSyntaxException

// ============================================================ pencarian

data class SearchQuery(
    val root: File,
    val name: String = "",
    val regex: Boolean = false,
    val caseSensitive: Boolean = false,
    val extensions: Set<String> = emptySet(),
    val content: String = "",
    val includeHidden: Boolean = false,
    val minSize: Long? = null,
    val maxSize: Long? = null,
)

data class SearchHit(val file: File, val isDirectory: Boolean, val size: Long)

data class SearchOutcome(
    val hits: List<SearchHit>,
    val truncated: Boolean,
    val cancelled: Boolean,
    val invalidPattern: Boolean,
    val scanned: Int,
)

/**
 * Pencarian rekursif: nama (teks/regex), ekstensi, ukuran, dan isi teks. Symlink tidak diikuti.
 * Pencarian isi hanya untuk file teks <= 2 MB dan memakai pencocokan teks biasa (bukan regex)
 * agar tidak rentan terhadap regex yang membuat proses macet.
 */
object FileSearch {
    const val MAX_CONTENT_BYTES: Long = 2L * 1024 * 1024
    private const val SNIFF_BYTES = 8192

    fun search(
        query: SearchQuery,
        maxResults: Int = 500,
        shouldContinue: () -> Boolean = { true },
    ): SearchOutcome {
        val nameMatches: (String) -> Boolean
        if (query.name.isEmpty()) {
            nameMatches = { _ -> true }
        } else if (query.regex) {
            val regex = try {
                Regex(query.name, if (query.caseSensitive) emptySet() else setOf(RegexOption.IGNORE_CASE))
            } catch (e: PatternSyntaxException) {
                return SearchOutcome(emptyList(), false, false, true, 0)
            }
            nameMatches = { n -> regex.containsMatchIn(n) }
        } else {
            nameMatches = { n -> n.contains(query.name, ignoreCase = !query.caseSensitive) }
        }

        val hits = ArrayList<SearchHit>()
        var scanned = 0
        var truncated = false
        var cancelled = false
        val folderEligible = query.extensions.isEmpty() && query.content.isEmpty() &&
            query.minSize == null && query.maxSize == null
        val stack = ArrayDeque<File>()
        stack.addLast(query.root)

        loop@ while (stack.isNotEmpty()) {
            val dir = stack.removeLast()
            val children = dir.listFiles() ?: continue
            for (child in children) {
                if (!shouldContinue()) {
                    cancelled = true
                    break@loop
                }
                if (!query.includeHidden && child.name.startsWith(".")) continue
                if (Files.isSymbolicLink(child.toPath())) continue
                scanned++
                val isDir = child.isDirectory
                if (isDir) {
                    stack.addLast(child)
                    if (folderEligible && query.name.isNotEmpty() && nameMatches(child.name)) {
                        hits += SearchHit(child, true, 0L)
                    }
                } else if (matchesFile(child, query, nameMatches)) {
                    hits += SearchHit(child, false, child.length())
                }
                if (hits.size >= maxResults) {
                    truncated = true
                    break@loop
                }
            }
        }
        return SearchOutcome(hits, truncated, cancelled, false, scanned)
    }

    private fun matchesFile(file: File, q: SearchQuery, nameMatches: (String) -> Boolean): Boolean {
        if (!nameMatches(file.name)) return false
        if (q.extensions.isNotEmpty() && file.extension.lowercase() !in q.extensions) return false
        val size = file.length()
        if (q.minSize != null && size < q.minSize) return false
        if (q.maxSize != null && size > q.maxSize) return false
        if (q.content.isNotEmpty()) return contentContains(file, q.content, q.caseSensitive)
        return true
    }

    private fun contentContains(file: File, needle: String, caseSensitive: Boolean): Boolean {
        if (file.length() > MAX_CONTENT_BYTES) return false
        val bytes = try {
            file.readBytes()
        } catch (e: IOException) {
            return false
        }
        val sniff = minOf(bytes.size, SNIFF_BYTES)
        for (i in 0 until sniff) if (bytes[i].toInt() == 0) return false
        return String(bytes, Charsets.UTF_8).contains(needle, ignoreCase = !caseSensitive)
    }
}

// ============================================================ analisis penyimpanan

enum class FileCategory {
    IMAGES,
    VIDEO,
    AUDIO,
    DOCUMENTS,
    ARCHIVES,
    APPS,
    OTHER,
    ;

    companion object {
        private val images = setOf("png", "jpg", "jpeg", "gif", "webp", "bmp", "heic", "heif", "svg")
        private val video = setOf("mp4", "mkv", "webm", "avi", "mov", "3gp", "m4v")
        private val audio = setOf("mp3", "wav", "flac", "ogg", "m4a", "aac", "opus")
        private val documents = setOf("pdf", "doc", "docx", "xls", "xlsx", "ppt", "pptx", "txt", "md", "rtf", "odt", "csv", "epub")
        private val archives = setOf("zip", "rar", "7z", "tar", "gz", "bz2", "xz")
        private val apps = setOf("apk", "xapk", "apks", "aab")

        fun of(fileName: String): FileCategory {
            val ext = fileName.substringAfterLast('.', "").lowercase()
            return when (ext) {
                in images -> IMAGES
                in video -> VIDEO
                in audio -> AUDIO
                in documents -> DOCUMENTS
                in archives -> ARCHIVES
                in apps -> APPS
                else -> OTHER
            }
        }
    }
}

data class SizedPath(val path: String, val bytes: Long, val isDirectory: Boolean)

data class StorageReport(
    val totalBytes: Long,
    val files: Int,
    val folders: Int,
    val byCategory: Map<FileCategory, Long>,
    val largestFiles: List<SizedPath>,
    val largestChildren: List<SizedPath>,
    val cancelled: Boolean,
)

/** Hanya membaca metadata (ukuran); tidak membuka isi file dan tidak mengikuti symlink. */
object StorageAnalyzer {
    fun analyze(root: File, top: Int = 20, shouldContinue: () -> Boolean = { true }): StorageReport {
        val byCategory = FileCategory.entries.associateWith { 0L }.toMutableMap()
        val largestFiles = PriorityQueue<SizedPath>(compareBy<SizedPath> { it.bytes })
        val children = ArrayList<SizedPath>()
        var total = 0L
        var files = 0
        var folders = 0
        var cancelled = false

        fun recordFile(file: File): Long {
            val size = file.length()
            files++
            byCategory[FileCategory.of(file.name)] = (byCategory[FileCategory.of(file.name)] ?: 0L) + size
            largestFiles.add(SizedPath(file.absolutePath, size, false))
            if (largestFiles.size > top) largestFiles.poll()
            return size
        }

        val top0 = root.listFiles() ?: emptyArray()
        outer@ for (child in top0) {
            if (!shouldContinue()) {
                cancelled = true
                break
            }
            if (Files.isSymbolicLink(child.toPath())) continue
            if (!child.isDirectory) {
                val size = recordFile(child)
                total += size
                children += SizedPath(child.absolutePath, size, false)
                continue
            }
            folders++
            var childBytes = 0L
            val stack = ArrayDeque<File>()
            stack.addLast(child)
            while (stack.isNotEmpty()) {
                if (!shouldContinue()) {
                    cancelled = true
                    break@outer
                }
                val dir = stack.removeLast()
                for (entry in dir.listFiles() ?: emptyArray()) {
                    if (Files.isSymbolicLink(entry.toPath())) continue
                    if (entry.isDirectory) {
                        folders++
                        stack.addLast(entry)
                    } else {
                        childBytes += recordFile(entry)
                    }
                }
            }
            total += childBytes
            children += SizedPath(child.absolutePath, childBytes, true)
        }
        return StorageReport(
            totalBytes = total,
            files = files,
            folders = folders,
            byCategory = byCategory,
            largestFiles = largestFiles.sortedByDescending { it.bytes },
            largestChildren = children.sortedByDescending { it.bytes }.take(top),
            cancelled = cancelled,
        )
    }
}

// ============================================================ duplikat

data class DuplicateGroup(val size: Long, val hash: String, val files: List<File>) {
    val reclaimableBytes: Long get() = size * (files.size - 1)
}

data class DuplicateReport(val groups: List<DuplicateGroup>, val scanned: Int, val cancelled: Boolean)

/**
 * Duplikat berdasarkan isi: kelompokkan per ukuran, lalu hash sebagian (64 KB pertama), lalu SHA-256 penuh.
 * Hanya melaporkan; tidak pernah menghapus apa pun sendiri. File kosong, symlink, dan (opsional) file tersembunyi dilewati.
 */
object DuplicateFinder {
    private const val PARTIAL_BYTES = 64 * 1024
    private const val BUFFER_SIZE = 64 * 1024

    fun find(
        root: File,
        minSize: Long = 1,
        includeHidden: Boolean = false,
        shouldContinue: () -> Boolean = { true },
    ): DuplicateReport {
        val bySize = HashMap<Long, MutableList<File>>()
        var scanned = 0
        val stack = ArrayDeque<File>()
        stack.addLast(root)
        while (stack.isNotEmpty()) {
            val dir = stack.removeLast()
            for (child in dir.listFiles() ?: emptyArray()) {
                if (!shouldContinue()) return DuplicateReport(emptyList(), scanned, true)
                if (!includeHidden && child.name.startsWith(".")) continue
                if (Files.isSymbolicLink(child.toPath())) continue
                if (child.isDirectory) {
                    stack.addLast(child)
                } else {
                    scanned++
                    val size = child.length()
                    if (size >= minSize) bySize.getOrPut(size) { ArrayList() }.add(child)
                }
            }
        }

        val groups = ArrayList<DuplicateGroup>()
        for ((size, candidates) in bySize) {
            if (candidates.size < 2) continue
            val partial = HashMap<String, MutableList<File>>()
            for (file in candidates) {
                val h = hash(file, PARTIAL_BYTES.toLong(), shouldContinue)
                    ?: if (!shouldContinue()) return DuplicateReport(emptyList(), scanned, true) else continue
                partial.getOrPut(h) { ArrayList() }.add(file)
            }
            for (sameStart in partial.values) {
                if (sameStart.size < 2) continue
                val full = HashMap<String, MutableList<File>>()
                for (file in sameStart) {
                    val h = hash(file, Long.MAX_VALUE, shouldContinue)
                        ?: if (!shouldContinue()) return DuplicateReport(emptyList(), scanned, true) else continue
                    full.getOrPut(h) { ArrayList() }.add(file)
                }
                for ((h, same) in full) {
                    if (same.size >= 2) groups += DuplicateGroup(size, h, same.sortedBy { it.absolutePath })
                }
            }
        }
        return DuplicateReport(groups.sortedByDescending { it.reclaimableBytes }, scanned, false)
    }

    private fun hash(file: File, limit: Long, shouldContinue: () -> Boolean): String? {
        val digest = MessageDigest.getInstance("SHA-256")
        val buffer = ByteArray(BUFFER_SIZE)
        var remaining = limit
        try {
            file.inputStream().use { input ->
                while (remaining > 0) {
                    if (!shouldContinue()) return null
                    val n = input.read(buffer, 0, minOf(buffer.size.toLong(), remaining).toInt())
                    if (n < 0) break
                    digest.update(buffer, 0, n)
                    remaining -= n
                }
            }
        } catch (e: IOException) {
            return null
        }
        return digest.digest().joinToString("") { "%02x".format(it.toInt() and 0xff) }
    }
}

/** Aturan pemilihan: dalam satu grup duplikat minimal satu file harus tetap tidak terpilih. */
object DuplicateSelection {
    fun selectExtras(groups: List<DuplicateGroup>): Set<String> =
        groups.flatMap { g -> g.files.drop(1).map { it.absolutePath } }.toSet()

    fun toggle(groups: List<DuplicateGroup>, selected: Set<String>, path: String): Set<String> {
        val group = groups.firstOrNull { g -> g.files.any { it.absolutePath == path } } ?: return selected
        if (path in selected) return selected - path
        val others = group.files.map { it.absolutePath }.filter { it != path }
        return if (others.all { it in selected }) selected else selected + path
    }
}
