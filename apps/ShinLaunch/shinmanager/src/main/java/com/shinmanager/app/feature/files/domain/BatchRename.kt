package com.shinmanager.app.feature.files.domain

import java.io.File
import java.io.InputStream
import java.nio.file.Files
import java.nio.file.LinkOption
import java.util.regex.PatternSyntaxException

enum class CaseMode { NONE, LOWER, UPPER }

/**
 * Aturan ganti nama massal. Urutan penerapan pada nama dasar (tanpa ekstensi):
 * cari/ganti -> huruf besar/kecil -> prefix/suffix -> counter; lalu ekstensi baru bila diisi.
 * Folder tidak punya ekstensi; file titik (".bashrc") dianggap tanpa ekstensi.
 */
data class RenameSpec(
    val find: String = "",
    val replace: String = "",
    val regex: Boolean = false,
    val caseSensitive: Boolean = true,
    val caseMode: CaseMode = CaseMode.NONE,
    val prefix: String = "",
    val suffix: String = "",
    val counterStart: Int? = null,
    val counterDigits: Int = 2,
    val counterAtEnd: Boolean = false,
    val newExtension: String? = null,
)

enum class RenameProblem { INVALID_NAME, DUPLICATE_TARGET, EXISTS_ON_DISK, INVALID_REGEX }

data class RenamePlanItem(
    val file: File,
    val oldName: String,
    val newName: String,
    val problem: RenameProblem?,
) {
    val changed: Boolean get() = newName != oldName
}

/** Catatan satu penggantian nama yang sudah dilakukan, untuk undo. */
data class AppliedRename(val currentPath: String, val originalName: String)

data class RenameResult(val applied: List<AppliedRename>, val failures: List<OpFailure>)

object BatchRename {

    /** Hanya menghitung rencana dan mendeteksi masalah; tidak mengubah apa pun di disk. */
    fun plan(files: List<File>, spec: RenameSpec): List<RenamePlanItem> {
        val regex: Regex? = if (spec.regex && spec.find.isNotEmpty()) {
            try {
                Regex(spec.find, if (spec.caseSensitive) emptySet() else setOf(RegexOption.IGNORE_CASE))
            } catch (e: PatternSyntaxException) {
                return files.map { RenamePlanItem(it, it.name, it.name, RenameProblem.INVALID_REGEX) }
            }
        } else {
            null
        }

        val proposed = files.mapIndexed { index, file -> file to newNameFor(file, index, spec, regex) }
        val sources = files.map { it.absolutePath }.toSet()
        val targetCounts = proposed.groupingBy { (file, name) -> File(file.parentFile, name).path }.eachCount()
        val renamedAway = proposed.filter { (file, name) -> name != file.name }.map { it.first.absolutePath }.toSet()

        return proposed.map { (file, name) ->
            val problem = when {
                name == file.name -> null
                FileOperations.validateName(name) == null || name != name.trim() -> RenameProblem.INVALID_NAME
                (targetCounts[File(file.parentFile, name).path] ?: 0) > 1 -> RenameProblem.DUPLICATE_TARGET
                existsOnDisk(File(file.parentFile, name), sources, renamedAway) -> RenameProblem.EXISTS_ON_DISK
                else -> null
            }
            RenamePlanItem(file, file.name, name, problem)
        }
    }

    /** Dua tahap (nama sementara -> nama akhir) agar pertukaran nama aman; gagal di tengah = semua dikembalikan. */
    fun apply(plan: List<RenamePlanItem>): RenameResult {
        val blocked = plan.filter { it.problem != null }
        if (blocked.isNotEmpty()) {
            return RenameResult(
                emptyList(),
                blocked.map { OpFailure(it.file.path, FailureReason.INVALID_NAME) },
            )
        }
        val items = plan.filter { it.changed }
        return twoPhase(items.map { Triple(it.file, it.newName, it.file.name) })
    }

    fun undo(applied: List<AppliedRename>): RenameResult =
        twoPhase(applied.map { Triple(File(it.currentPath), it.originalName, File(it.currentPath).name) })

    // ---- internal ----

    private fun twoPhase(moves: List<Triple<File, String, String>>): RenameResult {
        // Triple(file saat ini, nama tujuan, nama saat ini)
        val steps = ArrayList<Pair<File, File>>() // (dari, ke), untuk rollback
        fun rollback() {
            for ((from, to) in steps.asReversed()) to.renameTo(from)
            steps.clear()
        }
        val stamp = System.nanoTime()
        val temps = moves.mapIndexed { i, (file, _, _) -> File(file.parentFile, ".shinrename-$stamp-$i") }

        for ((i, move) in moves.withIndex()) {
            val file = move.first
            if (!exists(file) || !file.renameTo(temps[i])) {
                rollback()
                return RenameResult(emptyList(), listOf(OpFailure(file.path, FailureReason.IO_ERROR)))
            }
            steps += file to temps[i]
        }
        val applied = ArrayList<AppliedRename>()
        for ((i, move) in moves.withIndex()) {
            val target = File(move.first.parentFile, move.second)
            if (exists(target) || !temps[i].renameTo(target)) {
                rollback()
                return RenameResult(emptyList(), listOf(OpFailure(move.first.path, FailureReason.ALREADY_EXISTS)))
            }
            steps += temps[i] to target
            applied += AppliedRename(target.absolutePath, move.third)
        }
        return RenameResult(applied, emptyList())
    }

    private fun newNameFor(file: File, index: Int, spec: RenameSpec, regex: Regex?): String {
        val name = file.name
        val dot = if (file.isDirectory) -1 else name.lastIndexOf('.')
        var base = if (dot > 0) name.substring(0, dot) else name
        var ext = if (dot > 0) name.substring(dot + 1) else ""

        if (spec.find.isNotEmpty()) {
            base = if (regex != null) {
                base.replace(regex, spec.replace)
            } else {
                base.replace(spec.find, spec.replace, ignoreCase = !spec.caseSensitive)
            }
        }
        base = when (spec.caseMode) {
            CaseMode.NONE -> base
            CaseMode.LOWER -> base.lowercase()
            CaseMode.UPPER -> base.uppercase()
        }
        base = spec.prefix + base + spec.suffix
        spec.counterStart?.let { start ->
            val number = (start.toLong() + index.toLong()).toString()
                .padStart(spec.counterDigits.coerceIn(1, 9), '0')
            base = if (spec.counterAtEnd) "${base}_$number" else "${number}_$base"
        }
        spec.newExtension?.let { ext = it.trim().trimStart('.') }
        return if (ext.isEmpty()) base else "$base.$ext"
    }

    private fun exists(file: File): Boolean = Files.exists(file.toPath(), LinkOption.NOFOLLOW_LINKS)

    /** Target dianggap bentrok bila sudah ada di disk dan bukan milik file terpilih yang akan berganti nama. */
    private fun existsOnDisk(target: File, sources: Set<String>, renamedAway: Set<String>): Boolean {
        if (!exists(target)) return false
        val path = target.absolutePath
        return !(path in sources && path in renamedAway)
    }
}

// ============================================================ perbandingan folder

enum class CompareStatus { ONLY_LEFT, ONLY_RIGHT, DIFFERENT, SAME, TYPE_MISMATCH }

data class CompareEntry(val relativePath: String, val status: CompareStatus, val leftSize: Long?, val rightSize: Long?)

data class CompareReport(
    val entries: List<CompareEntry>,
    val cancelled: Boolean,
    val invalidRoots: Boolean = false,
) {
    fun count(status: CompareStatus): Int = entries.count { it.status == status }
}

/**
 * Membandingkan dua folder secara rekursif. [contentCompare] = true membandingkan isi byte demi byte
 * (berhenti di perbedaan pertama); false hanya membandingkan ukuran. Hanya membaca; tidak mengubah apa pun.
 */
object FolderCompare {
    private const val BUFFER = 64 * 1024

    fun compare(
        left: File,
        right: File,
        contentCompare: Boolean = true,
        shouldContinue: () -> Boolean = { true },
    ): CompareReport {
        if (!validRoot(left) || !validRoot(right)) {
            return CompareReport(emptyList(), cancelled = false, invalidRoots = true)
        }
        val l = index(left, shouldContinue) ?: return CompareReport(emptyList(), true)
        val r = index(right, shouldContinue) ?: return CompareReport(emptyList(), true)
        val entries = ArrayList<CompareEntry>()
        for (path in (l.keys + r.keys).sorted()) {
            if (!shouldContinue()) return CompareReport(entries, true)
            val a = l[path]
            val b = r[path]
            val entry = when {
                a != null && b == null -> CompareEntry(path, CompareStatus.ONLY_LEFT, sizeOf(a), null)
                a == null && b != null -> CompareEntry(path, CompareStatus.ONLY_RIGHT, null, sizeOf(b))
                a != null && b != null -> {
                    when {
                        a.isDirectory && b.isDirectory -> null
                        a.isDirectory != b.isDirectory ->
                            CompareEntry(path, CompareStatus.TYPE_MISMATCH, sizeOf(a), sizeOf(b))
                        else -> {
                            val same = if (a.length() != b.length()) {
                                false
                            } else if (!contentCompare) {
                                true
                            } else {
                                sameContent(a, b, shouldContinue)
                                    ?: return CompareReport(entries, true)
                            }
                            CompareEntry(path, if (same) CompareStatus.SAME else CompareStatus.DIFFERENT, a.length(), b.length())
                        }
                    }
                }
                else -> null
            }
            if (entry != null) entries += entry
        }
        return CompareReport(entries, false)
    }

    private fun validRoot(root: File): Boolean =
        !Files.isSymbolicLink(root.toPath()) && root.isDirectory

    private fun sizeOf(f: File): Long? = if (f.isDirectory) null else f.length()

    /** Peta path relatif -> File, tanpa mengikuti symlink. Null bila dibatalkan. */
    private fun index(root: File, shouldContinue: () -> Boolean): Map<String, File>? {
        val map = HashMap<String, File>()
        val stack = ArrayDeque<File>()
        stack.addLast(root)
        while (stack.isNotEmpty()) {
            val dir = stack.removeLast()
            for (child in dir.listFiles() ?: emptyArray()) {
                if (!shouldContinue()) return null
                if (Files.isSymbolicLink(child.toPath())) continue
                map[child.relativeTo(root).path.replace(File.separatorChar, '/')] = child
                if (child.isDirectory) stack.addLast(child)
            }
        }
        return map
    }

    private fun sameContent(a: File, b: File, shouldContinue: () -> Boolean): Boolean? = try {
        a.inputStream().buffered(BUFFER).use { ia ->
            b.inputStream().buffered(BUFFER).use { ib ->
                val bufA = ByteArray(BUFFER)
                val bufB = ByteArray(BUFFER)
                var result = true
                while (result) {
                    if (!shouldContinue()) return null
                    val na = readFully(ia, bufA)
                    val nb = readFully(ib, bufB)
                    if (na != nb || !prefixEquals(bufA, bufB, na)) {
                        result = false
                    } else if (na < BUFFER) {
                        break
                    }
                }
                result
            }
        }
    } catch (e: java.io.IOException) {
        false
    }

    /** Membaca sampai buffer penuh atau EOF (readNBytes baru ada di Android 13+, jadi tidak dipakai). */
    private fun readFully(input: InputStream, buffer: ByteArray): Int {
        var total = 0
        while (total < buffer.size) {
            val n = input.read(buffer, total, buffer.size - total)
            if (n < 0) break
            if (n == 0) {
                val single = input.read()
                if (single < 0) break
                buffer[total++] = single.toByte()
            } else {
                total += n
            }
        }
        return total
    }

    private fun prefixEquals(a: ByteArray, b: ByteArray, length: Int): Boolean {
        for (i in 0 until length) if (a[i] != b[i]) return false
        return true
    }
}
