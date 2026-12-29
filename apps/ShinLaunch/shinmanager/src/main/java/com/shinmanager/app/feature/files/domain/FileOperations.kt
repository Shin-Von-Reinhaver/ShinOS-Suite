package com.shinmanager.app.feature.files.domain

import java.io.File
import java.nio.file.FileAlreadyExistsException
import java.io.IOException
import java.nio.channels.Channels
import java.nio.file.Files
import java.nio.file.LinkOption
import java.nio.file.OpenOption
import java.nio.file.StandardOpenOption
import java.nio.file.attribute.BasicFileAttributes

/** Tidak ada opsi REPLACE: file yang sudah ada tidak pernah ditimpa diam-diam. */
enum class ConflictPolicy { SKIP, KEEP_BOTH }

enum class FailureReason {
    INVALID_NAME,
    ALREADY_EXISTS,
    INTO_ITSELF,
    NOT_FOUND,
    IO_ERROR,
    VERIFY_FAILED,
    SYMLINK_UNSUPPORTED,
    TOO_MANY_ITEMS,
    TOO_DEEP,
}

data class OpFailure(val path: String, val reason: FailureReason)

data class OpReport(val succeeded: Int, val skipped: Int, val failures: List<OpFailure>) {
    val failed: Int get() = failures.size
}

sealed interface OpResult {
    data class Ok(val file: File) : OpResult
    data class Failed(val reason: FailureReason) : OpResult
}

/**
 * Operasi file lokal berbasis java.io/nio, tanpa dependensi Android.
 * - Salinan ditulis ke berkas sementara lalu di-rename (atomik pada filesystem yang sama) dan ukurannya diverifikasi.
 * - Move lintas volume = copy, verifikasi, baru hapus sumber; sumber tidak dihapus bila salinan gagal.
 * - Symlink tidak diikuti dan tidak disalin (dilaporkan sebagai gagal).
 * - Delete bersifat permanen; konfirmasi menjadi tanggung jawab UI. Tempat sampah internal belum ada.
 */
object FileOperations {
    private const val MAX_NAME_BYTES = 255
    private const val BUFFER_SIZE = 64 * 1024
    private const val MAX_UNIQUE_TRIES = 100_000
    private const val MAX_TREE_ENTRIES = 100_000
    private const val MAX_TREE_DEPTH = 128

    /** Mengembalikan nama yang sudah di-trim, atau null bila tidak valid. */
    fun validateName(raw: String): String? {
        val name = raw.trim()
        if (name.isEmpty() || name == "." || name == "..") return null
        if (name.any { it == '/' || it == '\u0000' }) return null
        if (name.toByteArray(Charsets.UTF_8).size > MAX_NAME_BYTES) return null
        return name
    }

    fun createFolder(parent: File, rawName: String): OpResult {
        val name = validateName(rawName) ?: return OpResult.Failed(FailureReason.INVALID_NAME)
        if (!parent.isDirectory) return OpResult.Failed(FailureReason.NOT_FOUND)
        val target = File(parent, name)
        if (existsNoFollow(target)) return OpResult.Failed(FailureReason.ALREADY_EXISTS)
        return if (target.mkdir()) OpResult.Ok(target) else OpResult.Failed(FailureReason.IO_ERROR)
    }

    fun rename(file: File, rawName: String): OpResult {
        val name = validateName(rawName) ?: return OpResult.Failed(FailureReason.INVALID_NAME)
        if (!existsNoFollow(file)) return OpResult.Failed(FailureReason.NOT_FOUND)
        val parent = file.parentFile ?: return OpResult.Failed(FailureReason.IO_ERROR)
        if (name == file.name) return OpResult.Ok(file)
        val target = File(parent, name)
        if (existsNoFollow(target)) return OpResult.Failed(FailureReason.ALREADY_EXISTS)
        return if (file.renameTo(target)) OpResult.Ok(target) else OpResult.Failed(FailureReason.IO_ERROR)
    }

    /** Menyalin satu file dengan nama baru ke [destDir]; bila nama sudah ada diberi nomor, tidak pernah menimpa. */
    fun copyAs(src: File, destDir: File, desiredName: String): OpResult {
        val name = validateName(desiredName) ?: return OpResult.Failed(FailureReason.INVALID_NAME)
        if (!existsNoFollow(src)) return OpResult.Failed(FailureReason.NOT_FOUND)
        if (Files.isSymbolicLink(src.toPath()) || src.isDirectory) return OpResult.Failed(FailureReason.SYMLINK_UNSUPPORTED)
        if (!destDir.isDirectory) return OpResult.Failed(FailureReason.NOT_FOUND)
        val target = uniqueTarget(destDir, name, false) ?: return OpResult.Failed(FailureReason.IO_ERROR)
        val reason = copyFile(src, target)
        return if (reason == null) OpResult.Ok(target) else OpResult.Failed(reason)
    }

    fun copy(sources: List<File>, destDir: File, policy: ConflictPolicy): OpReport =
        transfer(sources, destDir, policy, isMove = false)

    fun move(sources: List<File>, destDir: File, policy: ConflictPolicy): OpReport =
        transfer(sources, destDir, policy, isMove = true)

    fun delete(files: List<File>): OpReport {
        var ok = 0
        val failures = mutableListOf<OpFailure>()
        for (file in files) {
            when {
                !existsNoFollow(file) -> failures += OpFailure(file.path, FailureReason.NOT_FOUND)
                deleteTree(file) -> ok++
                else -> failures += OpFailure(file.path, FailureReason.IO_ERROR)
            }
        }
        return OpReport(ok, 0, failures)
    }

    /** Nama unik "nama (1).ext" untuk KEEP_BOTH; folder tidak dipecah menjadi ekstensi. */
    fun uniqueTarget(dir: File, name: String, isDirectory: Boolean): File? {
        val first = File(dir, name)
        if (!existsNoFollow(first)) return first
        val dot = if (isDirectory) -1 else name.lastIndexOf('.')
        val base = if (dot > 0) name.substring(0, dot) else name
        val ext = if (dot > 0) name.substring(dot) else ""
        for (i in 1..MAX_UNIQUE_TRIES) {
            val candidate = File(dir, "$base ($i)$ext")
            if (!existsNoFollow(candidate)) return candidate
        }
        return null
    }

    // ---- internal ----

    private sealed interface Prepared {
        data class Ready(val target: File) : Prepared
        data object Skip : Prepared
        data class Fail(val reason: FailureReason) : Prepared
    }

    private fun transfer(
        sources: List<File>,
        destDir: File,
        policy: ConflictPolicy,
        isMove: Boolean,
    ): OpReport {
        var ok = 0
        var skipped = 0
        val failures = mutableListOf<OpFailure>()
        for (src in sources) {
            when (val prepared = prepare(src, destDir, policy, isMove)) {
                Prepared.Skip -> skipped++
                is Prepared.Fail -> failures += OpFailure(src.path, prepared.reason)
                is Prepared.Ready -> {
                    val reason = if (isMove) moveOne(src, prepared.target) else copyTree(src, prepared.target)
                    if (reason == null) ok++ else failures += OpFailure(src.path, reason)
                }
            }
        }
        return OpReport(ok, skipped, failures)
    }

    private fun prepare(src: File, destDir: File, policy: ConflictPolicy, isMove: Boolean): Prepared {
        if (!existsNoFollow(src)) return Prepared.Fail(FailureReason.NOT_FOUND)
        if (Files.isSymbolicLink(src.toPath())) return Prepared.Fail(FailureReason.SYMLINK_UNSUPPORTED)
        if (!destDir.isDirectory) return Prepared.Fail(FailureReason.NOT_FOUND)
        if (src.isDirectory && isSameOrInside(destDir, src)) return Prepared.Fail(FailureReason.INTO_ITSELF)
        if (isMove && sameLocation(src.parentFile, destDir)) return Prepared.Skip
        val direct = File(destDir, src.name)
        if (!existsNoFollow(direct)) return Prepared.Ready(direct)
        return when (policy) {
            ConflictPolicy.SKIP -> Prepared.Skip
            ConflictPolicy.KEEP_BOTH ->
                uniqueTarget(destDir, src.name, src.isDirectory)?.let { Prepared.Ready(it) }
                    ?: Prepared.Fail(FailureReason.IO_ERROR)
        }
    }

    private fun moveOne(src: File, target: File): FailureReason? {
        if (src.renameTo(target)) return null
        val reason = copyTree(src, target)
        if (reason != null) return reason
        return if (deleteTree(src)) null else FailureReason.IO_ERROR
    }

    private fun copyTree(src: File, target: File): FailureReason? {
        if (Files.isSymbolicLink(src.toPath())) return FailureReason.SYMLINK_UNSUPPORTED
        if (!src.isDirectory) return copyFile(src, target)
        if (!target.mkdir()) return FailureReason.IO_ERROR

        // Explicit stack avoids recursive calls on attacker-controlled folder depth.
        val pending = ArrayDeque<CopyFrame>()
        pending.addLast(CopyFrame(src, target, 0))
        var entries = 1
        while (pending.isNotEmpty()) {
            val frame = pending.removeLast()
            if (frame.restoreTimestamp) {
                frame.target.setLastModified(frame.source.lastModified())
                continue
            }
            if (frame.depth > MAX_TREE_DEPTH) {
                deleteTree(target)
                return FailureReason.TOO_DEEP
            }
            // Restore directory timestamps after all descendants have been created.
            pending.addLast(frame.copy(restoreTimestamp = true))
            try {
                Files.newDirectoryStream(frame.source.toPath()).use { children ->
                    for (childPath in children) {
                        entries++
                        if (entries > MAX_TREE_ENTRIES) {
                            deleteTree(target)
                            return FailureReason.TOO_MANY_ITEMS
                        }
                        if (frame.depth + 1 > MAX_TREE_DEPTH) {
                            deleteTree(target)
                            return FailureReason.TOO_DEEP
                        }
                        val child = childPath.toFile()
                        if (Files.isSymbolicLink(childPath)) {
                            deleteTree(target)
                            return FailureReason.SYMLINK_UNSUPPORTED
                        }
                        val childTarget = File(frame.target, child.name)
                        if (child.isDirectory) {
                            if (!childTarget.mkdir()) {
                                deleteTree(target)
                                return FailureReason.IO_ERROR
                            }
                            childTarget.setLastModified(child.lastModified())
                            pending.addLast(CopyFrame(child, childTarget, frame.depth + 1))
                        } else {
                            val reason = copyFile(child, childTarget)
                            if (reason != null) {
                                deleteTree(target)
                                return reason
                            }
                        }
                    }
                }
            } catch (_: IOException) {
                deleteTree(target)
                return FailureReason.IO_ERROR
            } catch (_: SecurityException) {
                deleteTree(target)
                return FailureReason.IO_ERROR
            }
        }
        return null
    }

    private data class CopyFrame(
        val source: File,
        val target: File,
        val depth: Int,
        val restoreTimestamp: Boolean = false,
    )

    private fun copyFile(src: File, target: File): FailureReason? {
        var temporary: File? = null
        return try {
            // Read attributes without following links, then open with NOFOLLOW_LINKS as a second
            // guard against a source path being replaced by a symlink between the two operations.
            val before = Files.readAttributes(
                src.toPath(),
                BasicFileAttributes::class.java,
                LinkOption.NOFOLLOW_LINKS,
            )
            if (!before.isRegularFile || before.isSymbolicLink) {
                return FailureReason.SYMLINK_UNSUPPORTED
            }
            val temp = Files.createTempFile(
                target.parentFile.toPath(),
                ".${target.name}.",
                ".shinpart",
            ).toFile()
            temporary = temp
            var copied = 0L
            val options = setOf<OpenOption>(StandardOpenOption.READ, LinkOption.NOFOLLOW_LINKS)
            Files.newByteChannel(src.toPath(), options).use { channel ->
                Channels.newInputStream(channel).use { input ->
                    temp.outputStream().use { output ->
                        val buffer = ByteArray(BUFFER_SIZE)
                        while (true) {
                            val count = input.read(buffer)
                            if (count < 0) break
                            output.write(buffer, 0, count)
                            copied += count
                        }
                    }
                }
            }
            val after = Files.readAttributes(
                src.toPath(),
                BasicFileAttributes::class.java,
                LinkOption.NOFOLLOW_LINKS,
            )
            val identityChanged = before.fileKey() != null &&
                after.fileKey() != null &&
                before.fileKey() != after.fileKey()
            val sourceChanged = identityChanged ||
                !after.isRegularFile ||
                before.size() != after.size() ||
                before.lastModifiedTime() != after.lastModifiedTime() ||
                copied != before.size()
            if (sourceChanged || temp.length() != copied) {
                FailureReason.VERIFY_FAILED
            } else {
                temp.setLastModified(before.lastModifiedTime().toMillis())
                try {
                    // No REPLACE_EXISTING: concurrent operations must never overwrite another result.
                    Files.move(temp.toPath(), target.toPath())
                    null
                } catch (_: FileAlreadyExistsException) {
                    FailureReason.ALREADY_EXISTS
                }
            }
        } catch (_: IOException) {
            FailureReason.IO_ERROR
        } catch (_: SecurityException) {
            FailureReason.IO_ERROR
        } finally {
            temporary?.delete()
        }
    }

    private fun deleteTree(file: File): Boolean {
        // Preflight the complete subtree before deleting anything. This avoids partial destructive
        // operations merely because a tree exceeds our safety budget.
        val pending = ArrayDeque<Pair<File, Int>>()
        pending.addLast(file to 0)
        var discovered = 1
        while (pending.isNotEmpty()) {
            val (current, depth) = pending.removeLast()
            if (depth > MAX_TREE_DEPTH) return false
            if (!Files.isSymbolicLink(current.toPath()) && current.isDirectory) {
                try {
                    Files.newDirectoryStream(current.toPath()).use { children ->
                        for (childPath in children) {
                            val childDepth = depth + 1
                            if (childDepth > MAX_TREE_DEPTH) return false
                            discovered++
                            if (discovered > MAX_TREE_ENTRIES) return false
                            pending.addLast(childPath.toFile() to childDepth)
                        }
                    }
                } catch (_: IOException) {
                    return false
                } catch (_: SecurityException) {
                    return false
                }
            }
        }
        return deleteTreeBounded(file)
    }

    private fun deleteTreeBounded(file: File): Boolean {
        val isLink = Files.isSymbolicLink(file.toPath())
        if (!isLink && file.isDirectory) {
            try {
                Files.newDirectoryStream(file.toPath()).use { children ->
                    for (child in children) {
                        if (!deleteTreeBounded(child.toFile())) return false
                    }
                }
            } catch (_: IOException) {
                return false
            } catch (_: SecurityException) {
                return false
            }
        }
        return file.delete()
    }

    private fun existsNoFollow(file: File): Boolean =
        Files.exists(file.toPath(), LinkOption.NOFOLLOW_LINKS)

    private fun isSameOrInside(candidate: File, ancestor: File): Boolean = try {
        candidate.canonicalFile.toPath().startsWith(ancestor.canonicalFile.toPath())
    } catch (e: IOException) {
        true // tidak bisa dipastikan: anggap berbahaya
    }

    private fun sameLocation(a: File?, b: File): Boolean = try {
        a != null && a.canonicalFile == b.canonicalFile
    } catch (e: IOException) {
        false
    }
}
