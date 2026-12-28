package com.shinmanager.app.feature.files.domain

import java.io.File
import java.io.IOException
import java.io.OutputStream
import java.nio.file.Files
import net.lingala.zip4j.ZipFile
import net.lingala.zip4j.model.ZipParameters
import net.lingala.zip4j.model.enums.AesKeyStrength
import net.lingala.zip4j.model.enums.EncryptionMethod

private class EncryptedZipLimitException(val problem: ArchiveProblem) : IOException()

/** AES-256 ZIP creation and bounded, path-safe extraction. Password arrays are wiped on exit. */
object EncryptedZipEngine {
    private const val MAX_ENTRIES = 50_000
    private const val MAX_BYTES = 16L * 1024 * 1024 * 1024
    private const val BUFFER_SIZE = 64 * 1024

    fun create(sources: List<File>, output: File, password: CharArray): ArchiveReport {
        if (password.size < 8 || sources.isEmpty() || output.exists()) {
            password.fill(0.toChar())
            return ArchiveReport(0, 0, 0, emptyList(), ArchiveProblem.IO_ERROR)
        }
        val parent = output.parentFile
        if (parent == null || !parent.isDirectory) {
            password.fill(0.toChar())
            return ArchiveReport(0, 0, 0, emptyList(), ArchiveProblem.IO_ERROR)
        }
        val preflight = preflight(sources, output)
        if (preflight != null) {
            password.fill(0.toChar())
            return ArchiveReport(0, 0, 0, emptyList(), preflight)
        }
        val temporary = try {
            Files.createTempFile(parent.toPath(), ".${output.name.take(32)}.", ".shinpart").toFile()
        } catch (_: IOException) {
            password.fill(0.toChar())
            return ArchiveReport(0, 0, 0, emptyList(), ArchiveProblem.IO_ERROR)
        }
        temporary.delete()
        return try {
            val zip = ZipFile(temporary, password)
            val parameters = ZipParameters().apply {
                isEncryptFiles = true
                encryptionMethod = EncryptionMethod.AES
                aesKeyStrength = AesKeyStrength.KEY_STRENGTH_256
                symbolicLinkAction = ZipParameters.SymbolicLinkAction.INCLUDE_LINK_ONLY
            }
            sources.forEach { source ->
                if (Files.isSymbolicLink(source.toPath())) return@forEach
                if (source.isDirectory) zip.addFolder(source, parameters) else zip.addFile(source, parameters)
            }
            Files.move(temporary.toPath(), output.toPath())
            ArchiveReport(
                files = preflightFiles(sources),
                folders = preflightFolders(sources),
                bytes = sources.sumOf { source -> if (source.isFile && !Files.isSymbolicLink(source.toPath())) source.length() else 0L },
                issues = emptyList(),
            )
        } catch (_: Exception) {
            temporary.delete()
            ArchiveReport(0, 0, 0, emptyList(), ArchiveProblem.IO_ERROR)
        } finally {
            password.fill(0.toChar())
        }
    }

    fun extract(
        archive: File,
        destination: File,
        password: CharArray?,
        maxEntries: Int = MAX_ENTRIES,
        maxTotalBytes: Long = MAX_BYTES,
        shouldContinue: () -> Boolean = { true },
    ): ArchiveReport {
        if (!destination.isDirectory || !destination.list().isNullOrEmpty()) {
            password?.fill(0.toChar())
            return ArchiveReport(0, 0, 0, emptyList(), ArchiveProblem.DESTINATION_NOT_EMPTY)
        }
        val root = try {
            destination.canonicalFile
        } catch (_: IOException) {
            password?.fill(0.toChar())
            return ArchiveReport(0, 0, 0, emptyList(), ArchiveProblem.IO_ERROR)
        }
        val issues = mutableListOf<ArchiveIssue>()
        val seen = HashSet<String>()
        var entries = 0
        var files = 0
        var folders = 0
        var bytes = 0L
        var encrypted = false

        fun abort(problem: ArchiveProblem): ArchiveReport {
            root.listFiles()?.forEach { it.deleteRecursively() }
            return ArchiveReport(0, 0, 0, issues, problem)
        }

        return try {
            val zip = ZipFile(archive, password)
            encrypted = zip.isEncrypted
            if (encrypted && (password == null || password.isEmpty())) return abort(ArchiveProblem.ENCRYPTED)
            val headers = zip.fileHeaders ?: return abort(ArchiveProblem.CORRUPT)
            for (header in headers) {
                if (!shouldContinue()) return abort(ArchiveProblem.CANCELLED)
                if (entries >= maxEntries) return abort(ArchiveProblem.TOO_MANY_ENTRIES)
                entries++
                val name = normalize(header.fileName)
                if (name == null) {
                    issues += ArchiveIssue(header.fileName, ArchiveProblem.UNSAFE_PATH)
                    continue
                }
                if (name.isEmpty()) continue
                if (!seen.add(name)) {
                    issues += ArchiveIssue(header.fileName, ArchiveProblem.UNSAFE_PATH)
                    continue
                }
                val attributes = header.externalFileAttributes
                val isLink = attributes != null && attributes.size >= 4 &&
                    ((attributes[3].toInt() and 0x20) != 0)
                if (isLink) {
                    issues += ArchiveIssue(header.fileName, ArchiveProblem.SYMLINK_SKIPPED)
                    continue
                }
                val target = File(root, name)
                val canonical = try { target.canonicalFile } catch (_: IOException) { null }
                if (canonical == null || !canonical.toPath().startsWith(root.toPath())) {
                    issues += ArchiveIssue(header.fileName, ArchiveProblem.UNSAFE_PATH)
                    continue
                }
                if (header.isDirectory) {
                    if (target.exists()) {
                        if (!target.isDirectory) issues += ArchiveIssue(header.fileName, ArchiveProblem.IO_ERROR)
                    } else if (target.mkdirs()) folders++ else issues += ArchiveIssue(header.fileName, ArchiveProblem.IO_ERROR)
                    continue
                }
                val parent = target.parentFile ?: return abort(ArchiveProblem.UNSAFE_PATH)
                if (!parent.isDirectory && !parent.mkdirs()) {
                    issues += ArchiveIssue(header.fileName, ArchiveProblem.IO_ERROR)
                    continue
                }
                if (target.exists()) {
                    issues += ArchiveIssue(header.fileName, ArchiveProblem.UNSAFE_PATH)
                    continue
                }
                val temporary = try {
                    Files.createTempFile(parent.toPath(), ".${target.name.take(32)}.", ".shinpart").toFile()
                } catch (_: IOException) {
                    issues += ArchiveIssue(header.fileName, ArchiveProblem.IO_ERROR)
                    continue
                }
                try {
                    val written = temporary.outputStream().buffered().use { output ->
                        zip.getInputStream(header).use { input ->
                            copy(input, output, maxTotalBytes - bytes, shouldContinue).also { bytes += it }
                        }
                    }
                    if (written > root.usableSpace) return abort(ArchiveProblem.NO_SPACE)
                    Files.move(temporary.toPath(), target.toPath())
                    if (header.lastModifiedTimeEpoch > 0) target.setLastModified(header.lastModifiedTimeEpoch)
                    files++
                } finally {
                    temporary.delete()
                }
            }
            ArchiveReport(files, folders, bytes, issues)
        } catch (error: EncryptedZipLimitException) {
            abort(error.problem)
        } catch (_: Exception) {
            abort(if (encrypted || password != null) ArchiveProblem.ENCRYPTED else ArchiveProblem.CORRUPT)
        } finally {
            password?.fill(0.toChar())
        }
    }

    private fun preflight(sources: List<File>, output: File): ArchiveProblem? {
        val outputParent = try {
            output.parentFile?.canonicalFile?.toPath() ?: return ArchiveProblem.IO_ERROR
        } catch (_: IOException) {
            return ArchiveProblem.IO_ERROR
        }
        val outputPath = try {
            output.canonicalFile.toPath()
        } catch (_: IOException) {
            return ArchiveProblem.IO_ERROR
        }
        val names = HashSet<String>()
        val rootNames = HashSet<String>()
        var count = 0
        var bytes = 0L
        fun visit(file: File, relative: String): ArchiveProblem? {
            if (Files.isSymbolicLink(file.toPath())) return null
            if (!file.exists()) return ArchiveProblem.IO_ERROR
            count++
            if (count > MAX_ENTRIES) return ArchiveProblem.TOO_MANY_ENTRIES
            if (!names.add(relative)) return ArchiveProblem.UNSAFE_PATH
            if (file.isFile) {
                if (file.length() > MAX_BYTES - bytes) return ArchiveProblem.TOO_LARGE
                bytes += file.length()
            } else if (file.isDirectory) {
                val children = file.listFiles() ?: return ArchiveProblem.IO_ERROR
                for (child in children) {
                    val problem = visit(child, "$relative/${child.name}")
                    if (problem != null) return problem
                }
            }
            return null
        }
        for (source in sources) {
            if (!rootNames.add(source.name)) return ArchiveProblem.UNSAFE_PATH
            if (!Files.isSymbolicLink(source.toPath()) && source.isDirectory) {
                val sourcePath = try {
                    source.canonicalFile.toPath()
                } catch (_: IOException) {
                    return ArchiveProblem.IO_ERROR
                }
                // The temporary archive is created beside the requested output. If that location
                // is inside a source directory, addFolder would discover the archive being written.
                if (outputParent.startsWith(sourcePath) || outputPath.startsWith(sourcePath)) {
                    return ArchiveProblem.UNSAFE_PATH
                }
            }
            val problem = visit(source, source.name)
            if (problem != null) return problem
        }
        return null
    }

    private fun preflightFiles(sources: List<File>): Int {
        var count = 0
        fun visit(file: File) {
            if (Files.isSymbolicLink(file.toPath())) return
            if (file.isFile) count++
            else if (file.isDirectory) file.listFiles()?.forEach(::visit)
        }
        sources.forEach(::visit)
        return count
    }

    private fun preflightFolders(sources: List<File>): Int {
        var count = 0
        fun visit(file: File) {
            if (Files.isSymbolicLink(file.toPath())) return
            if (file.isDirectory) {
                count++
                file.listFiles()?.forEach(::visit)
            }
        }
        sources.forEach(::visit)
        return count
    }

    private fun copy(
        input: java.io.InputStream,
        output: OutputStream,
        remaining: Long,
        shouldContinue: () -> Boolean,
    ): Long {
        val buffer = ByteArray(BUFFER_SIZE)
        var total = 0L
        while (true) {
            val count = input.read(buffer)
            if (count < 0) break
            if (!shouldContinue()) throw EncryptedZipLimitException(ArchiveProblem.CANCELLED)
            if (count.toLong() > remaining - total) throw EncryptedZipLimitException(ArchiveProblem.TOO_LARGE)
            output.write(buffer, 0, count)
            total += count
        }
        return total
    }

    private fun normalize(raw: String): String? {
        val name = raw.replace('\\', '/')
        if (name.isEmpty() || name.startsWith("/") || name.contains('\u0000')) return null
        if (name.length >= 2 && name[1] == ':' && name[0].isLetter()) return null
        val parts = name.split('/')
        if (parts.any { it == ".." }) return null
        return parts.filter { it.isNotEmpty() && it != "." }.joinToString("/")
    }
}
