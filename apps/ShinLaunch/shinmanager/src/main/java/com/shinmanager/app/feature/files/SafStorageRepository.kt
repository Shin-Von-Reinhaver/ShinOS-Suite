package com.shinmanager.app.feature.files

import android.content.Context
import android.net.Uri
import androidx.documentfile.provider.DocumentFile
import java.io.IOException
import java.io.OutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/** SAF backend: uses persisted document URIs, never assumes a URI is a filesystem path. */
internal fun isSafTreeRoot(treeRootDocumentUri: String?, documentUri: String): Boolean =
    treeRootDocumentUri != null && treeRootDocumentUri == documentUri
internal fun isSafRenameConflict(
    currentDocumentUri: String,
    newName: String,
    siblingDocuments: List<Pair<String, String?>>,
): Boolean = siblingDocuments.any { (uri, name) -> uri != currentDocumentUri && name == newName }

data class SafEntry(
    val uri: Uri, val name: String, val isDirectory: Boolean,
    val mimeType: String?, val size: Long, val lastModified: Long,
)

sealed interface SafResult<out T> {
    data class Success<T>(val value: T) : SafResult<T>
    data class Failure(val reason: SafFailure, val cause: Throwable? = null) : SafResult<Nothing>
}

enum class SafFailure {
    ACCESS_REVOKED, NOT_FOUND, NOT_DIRECTORY, INVALID_NAME, ALREADY_EXISTS,
    UNSUPPORTED_OPERATION, IO_ERROR
}


/**
 * Converts SAF/provider exceptions into the repository's stable result contract.
 * Keep rollback inside the operation so cleanup runs before this boundary maps the error.
 */
internal inline fun <T> safOperation(block: () -> SafResult<T>): SafResult<T> = try {
    block()
} catch (error: SecurityException) {
    SafResult.Failure(SafFailure.ACCESS_REVOKED, error)
} catch (error: IOException) {
    SafResult.Failure(SafFailure.IO_ERROR, error)
} catch (error: Exception) {
    SafResult.Failure(SafFailure.IO_ERROR, error)
}


class SafStorageRepository(private val context: Context) {
    private val resolver get() = context.contentResolver

    fun list(treeUri: Uri, directoryUri: Uri = treeUri, showHidden: Boolean = false): SafResult<List<SafEntry>> {
        return safOperation {
            val directory = resolve(treeUri, directoryUri) ?: return@safOperation SafResult.Failure(SafFailure.NOT_FOUND)
            if (!directory.isDirectory) return@safOperation SafResult.Failure(SafFailure.NOT_DIRECTORY)
            return@safOperation try {
                val entries = directory.listFiles()
                    .filter { showHidden || !it.name.orEmpty().startsWith(".") }
                    .map { doc -> SafEntry(doc.uri, doc.name.orEmpty(), doc.isDirectory, doc.type,
                        if (doc.isDirectory) 0L else doc.length().coerceAtLeast(0L), doc.lastModified().coerceAtLeast(0L)) }
                    .sortedWith(compareByDescending<SafEntry> { it.isDirectory }
                        .thenBy(String.CASE_INSENSITIVE_ORDER) { it.name })
                SafResult.Success(entries)
            } catch (error: SecurityException) {
                SafResult.Failure(SafFailure.ACCESS_REVOKED, error)
            } catch (error: Exception) {
                SafResult.Failure(SafFailure.IO_ERROR, error)
            }

}
    }

    fun createDirectory(treeUri: Uri, parentUri: Uri, name: String) =
        create(treeUri, parentUri, name, true, null)

    fun createFile(treeUri: Uri, parentUri: Uri, name: String, mimeType: String) =
        create(treeUri, parentUri, name, false, mimeType)

    private fun create(treeUri: Uri, parentUri: Uri, name: String, directory: Boolean, mimeType: String?): SafResult<Uri> {
        return safOperation {
            if (!isValidName(name)) return@safOperation SafResult.Failure(SafFailure.INVALID_NAME)
            val parent = resolve(treeUri, parentUri) ?: return@safOperation SafResult.Failure(SafFailure.NOT_FOUND)
            if (!parent.isDirectory) return@safOperation SafResult.Failure(SafFailure.NOT_DIRECTORY)
            if (parent.findFile(name) != null) return@safOperation SafResult.Failure(SafFailure.ALREADY_EXISTS)
            return@safOperation try {
                val created = if (directory) parent.createDirectory(name) else parent.createFile(mimeType!!, name)
                if (created == null) SafResult.Failure(SafFailure.IO_ERROR) else SafResult.Success(created.uri)
            } catch (error: SecurityException) {
                SafResult.Failure(SafFailure.ACCESS_REVOKED, error)
            } catch (error: Exception) {
                SafResult.Failure(SafFailure.IO_ERROR, error)
            }

}
    }

    fun rename(treeUri: Uri, documentUri: Uri, newName: String): SafResult<Uri> = safOperation {
        if (!isValidName(newName)) return@safOperation SafResult.Failure(SafFailure.INVALID_NAME)
        val document = resolve(treeUri, documentUri) ?: return@safOperation SafResult.Failure(SafFailure.NOT_FOUND)
        if (isTreeRoot(treeUri, document.uri)) {
            return@safOperation SafResult.Failure(SafFailure.UNSUPPORTED_OPERATION)
        }
        if (document.name == newName) return@safOperation SafResult.Success(document.uri)

        val parent = findParent(treeUri, document.uri)
            ?: return@safOperation SafResult.Failure(SafFailure.NOT_FOUND)
        val siblings = parent.listFiles()
        val siblingNames = siblings.map { it.uri.toString() to it.name }
        if (isSafRenameConflict(document.uri.toString(), newName, siblingNames)) {
            return@safOperation SafResult.Failure(SafFailure.ALREADY_EXISTS)
        }
        if (!document.renameTo(newName)) return@safOperation SafResult.Failure(SafFailure.IO_ERROR)

        // Some SAF providers return a new document URI after rename; refresh it from the parent.
        val renamed = parent.listFiles().firstOrNull { it.name == newName }
        SafResult.Success(renamed?.uri ?: document.uri)
    }

    fun delete(treeUri: Uri, documentUri: Uri): SafResult<Boolean> {
        return safOperation {
            val document = resolve(treeUri, documentUri) ?: return@safOperation SafResult.Failure(SafFailure.NOT_FOUND)
            if (isTreeRoot(treeUri, document.uri)) return@safOperation SafResult.Failure(SafFailure.UNSUPPORTED_OPERATION)
            return@safOperation try {
                if (document.delete()) SafResult.Success(true) else SafResult.Failure(SafFailure.IO_ERROR)
            } catch (error: SecurityException) {
                SafResult.Failure(SafFailure.ACCESS_REVOKED, error)
            } catch (error: Exception) {
                SafResult.Failure(SafFailure.IO_ERROR, error)
            }

}
    }

    fun copy(treeUri: Uri, sourceUri: Uri, destinationUri: Uri, conflictRename: Boolean = true): SafResult<Uri> {
        return safOperation {
            val source = resolve(treeUri, sourceUri) ?: return@safOperation SafResult.Failure(SafFailure.NOT_FOUND)
            val destination = resolve(treeUri, destinationUri) ?: return@safOperation SafResult.Failure(SafFailure.NOT_FOUND)
            if (!destination.isDirectory) return@safOperation SafResult.Failure(SafFailure.NOT_DIRECTORY)
            if (sourceUri == destinationUri || isDescendant(destination, source)) {
                return@safOperation SafResult.Failure(SafFailure.UNSUPPORTED_OPERATION)
            }
            return@safOperation try {
                val name = availableName(destination, source.name.orEmpty(), conflictRename)
                    ?: return@safOperation SafResult.Failure(SafFailure.ALREADY_EXISTS)
                SafResult.Success(copyDocument(source, destination, name).uri)
            } catch (error: SecurityException) {
                SafResult.Failure(SafFailure.ACCESS_REVOKED, error)
            } catch (error: Exception) {
                SafResult.Failure(SafFailure.IO_ERROR, error)
            }

}
    }

    /** Copy first, then delete. If deletion fails, the source is retained to prevent data loss. */
    fun move(treeUri: Uri, sourceUri: Uri, destinationUri: Uri, conflictRename: Boolean = true): SafResult<Uri> {
        return safOperation {
            // A selected SAF tree root is a permission boundary, not a movable child document.
            val source = resolve(treeUri, sourceUri) ?: return@safOperation SafResult.Failure(SafFailure.NOT_FOUND)
            if (isTreeRoot(treeUri, source.uri)) return@safOperation SafResult.Failure(SafFailure.UNSUPPORTED_OPERATION)
            val copied = when (val result = copy(treeUri, sourceUri, destinationUri, conflictRename)) {
                is SafResult.Success -> result.value
                is SafResult.Failure -> return@safOperation result
            }
            return@safOperation when (val removed = delete(treeUri, sourceUri)) {
                is SafResult.Success -> SafResult.Success(copied)
                is SafResult.Failure -> SafResult.Failure(removed.reason, removed.cause)
            }

}
    }

    /** Copy a document between two independently granted SAF trees. */
    fun copyBetween(
        sourceTreeUri: Uri, sourceUri: Uri,
        destinationTreeUri: Uri, destinationUri: Uri,
        conflictRename: Boolean = true,
    ): SafResult<Uri> {
        return safOperation {
            val source = resolve(sourceTreeUri, sourceUri) ?: return@safOperation SafResult.Failure(SafFailure.NOT_FOUND)
            val destination = resolve(destinationTreeUri, destinationUri) ?: return@safOperation SafResult.Failure(SafFailure.NOT_FOUND)
            if (!destination.isDirectory) return@safOperation SafResult.Failure(SafFailure.NOT_DIRECTORY)
            if (sourceUri == destinationUri || isDescendant(destination, source)) {
                return@safOperation SafResult.Failure(SafFailure.UNSUPPORTED_OPERATION)
            }
            return@safOperation try {
                val name = availableName(destination, source.name.orEmpty(), conflictRename)
                    ?: return@safOperation SafResult.Failure(SafFailure.ALREADY_EXISTS)
                SafResult.Success(copyDocument(source, destination, name).uri)
            } catch (error: SecurityException) {
                SafResult.Failure(SafFailure.ACCESS_REVOKED, error)
            } catch (error: Exception) {
                SafResult.Failure(SafFailure.IO_ERROR, error)
            }

}
    }

    /** Cross-tree move is copy-then-delete; source is retained if deletion fails. */
    fun moveBetween(
        sourceTreeUri: Uri, sourceUri: Uri,
        destinationTreeUri: Uri, destinationUri: Uri,
        conflictRename: Boolean = true,
    ): SafResult<Uri> {
        return safOperation {
            // Never copy a whole granted tree and then attempt an impossible root deletion.
            val source = resolve(sourceTreeUri, sourceUri) ?: return@safOperation SafResult.Failure(SafFailure.NOT_FOUND)
            if (isTreeRoot(sourceTreeUri, source.uri)) return@safOperation SafResult.Failure(SafFailure.UNSUPPORTED_OPERATION)
            val copied = when (val result = copyBetween(sourceTreeUri, sourceUri, destinationTreeUri, destinationUri, conflictRename)) {
                is SafResult.Success -> result.value
                is SafResult.Failure -> return@safOperation result
            }
            return@safOperation when (val removed = delete(sourceTreeUri, sourceUri)) {
                is SafResult.Success -> SafResult.Success(copied)
                is SafResult.Failure -> SafResult.Failure(removed.reason, removed.cause)
            }

}
    }

    /** Lists archive entries without extracting them; expanded bytes are bounded against ZIP bombs. */
    fun listZipEntries(archiveUri: Uri): SafResult<List<SafZipEntryInfo>> = try {
        resolver.openInputStream(archiveUri).use { input ->
            if (input == null) throw IOException("Cannot read ZIP archive")
            SafResult.Success(SafZipListingReader.read(input))
        }
    } catch (error: SecurityException) {
        SafResult.Failure(SafFailure.ACCESS_REVOKED, error)
    } catch (error: Exception) {
        SafResult.Failure(SafFailure.IO_ERROR, error)
    }

    fun createZip(treeUri: Uri, sourceUri: Uri, parentUri: Uri): SafResult<Uri> {
        return safOperation {
            val source = resolve(treeUri, sourceUri) ?: return@safOperation SafResult.Failure(SafFailure.NOT_FOUND)
            val parent = resolve(treeUri, parentUri) ?: return@safOperation SafResult.Failure(SafFailure.NOT_FOUND)
            if (!parent.isDirectory) return@safOperation SafResult.Failure(SafFailure.NOT_DIRECTORY)
            val parentInsideSource = source.isDirectory && isDescendant(parent, source)
            if (!isSafeZipDestination(source.uri, parent.uri, source.isDirectory, parentInsideSource)) {
                return@safOperation SafResult.Failure(SafFailure.UNSUPPORTED_OPERATION)
            }
            val baseName = source.name?.takeIf { it.isNotBlank() } ?: "Archive"
            val zipName = availableName(parent, "$baseName.zip", true) ?: return@safOperation SafResult.Failure(SafFailure.ALREADY_EXISTS)
            val target = parent.createFile("application/zip", zipName) ?: return@safOperation SafResult.Failure(SafFailure.IO_ERROR)
            return@safOperation try {
                resolver.openOutputStream(target.uri, "w").use { raw ->
                    if (raw == null) throw IOException("Cannot open ZIP output")
                    ZipOutputStream(raw.buffered()).use { zip -> zipDocument(source, zip, baseName, SafCopyGuard(), 0) }
                }
                SafResult.Success(target.uri)
            } catch (error: Exception) {
                target.delete()
                SafResult.Failure(if (error is SecurityException) SafFailure.ACCESS_REVOKED else SafFailure.IO_ERROR, error)
            }

}
    }

    fun extractZip(treeUri: Uri, archiveUri: Uri, parentUri: Uri): SafResult<Uri> {
        return safOperation {
            val archive = resolve(treeUri, archiveUri) ?: return@safOperation SafResult.Failure(SafFailure.NOT_FOUND)
            val parent = resolve(treeUri, parentUri) ?: return@safOperation SafResult.Failure(SafFailure.NOT_FOUND)
            if (!parent.isDirectory) return@safOperation SafResult.Failure(SafFailure.NOT_DIRECTORY)
            val baseName = archive.name.orEmpty().substringBeforeLast('.').ifBlank { "Extracted" }
            val folderName = availableName(parent, baseName, true) ?: return@safOperation SafResult.Failure(SafFailure.ALREADY_EXISTS)
            val destination = parent.createDirectory(folderName) ?: return@safOperation SafResult.Failure(SafFailure.IO_ERROR)
            return@safOperation try {
                var count = 0
                var totalBytes = 0L
                resolver.openInputStream(archive.uri).use { raw ->
                    if (raw == null) throw IOException("Cannot read ZIP archive")
                    ZipInputStream(raw.buffered()).use { zip ->
                        while (true) {
                            val entry = zip.nextEntry ?: break
                            count++
                            if (count > 10_000) throw IOException("ZIP contains too many entries")
                            val segments = safeZipSegments(entry.name) ?: throw IOException("Unsafe ZIP entry path")
                            val isDirectory = entry.isDirectory || entry.name.endsWith("/")
                            val depth = if (isDirectory) segments.size else segments.size - 1
                            if (depth > SafCopyGuard.DEFAULT_MAX_DEPTH) throw IOException("ZIP folder nesting exceeds ${SafCopyGuard.DEFAULT_MAX_DEPTH} levels")
                            var folder = destination
                            segments.dropLast(1).forEach { segment ->
                                val existing = folder.findFile(segment)
                                folder = when {
                                    existing == null -> folder.createDirectory(segment) ?: throw IOException("Cannot create folder")
                                    existing.isDirectory -> existing
                                    else -> throw IOException("ZIP path conflicts with a file")
                                }
                            }
                            val leaf = segments.last()
                            if (isDirectory) {
                                val existing = folder.findFile(leaf)
                                if (existing == null) folder.createDirectory(leaf) ?: throw IOException("Cannot create folder")
                                else if (!existing.isDirectory) throw IOException("ZIP path conflicts with a file")
                                // Malformed directory entries can contain expanded payload too. Drain and
                                // count it rather than letting closeEntry() inflate unbounded data.
                                totalBytes = drainZipEntryPayload(zip, null, totalBytes)
                            } else {
                                val outputName = availableName(folder, leaf, true) ?: throw IOException("Cannot allocate output name")
                                val outputFile = folder.createFile("application/octet-stream", outputName) ?: throw IOException("Cannot create output file")
                                try {
                                    resolver.openOutputStream(outputFile.uri, "w").use { output ->
                                        if (output == null) throw IOException("Cannot write extracted file")
                                        totalBytes = drainZipEntryPayload(zip, output, totalBytes)
                                    }
                                } catch (error: Exception) {
                                    outputFile.delete()
                                    throw error
                                }
                            }
                            zip.closeEntry()
                        }
                    }
                }
                SafResult.Success(destination.uri)
            } catch (error: Exception) {
                destination.delete()
                SafResult.Failure(if (error is SecurityException) SafFailure.ACCESS_REVOKED else SafFailure.IO_ERROR, error)
            }

}
    }

    private fun zipDocument(
        source: DocumentFile,
        zip: ZipOutputStream,
        entryPath: String,
        guard: SafCopyGuard,
        depth: Int,
    ) {
        guard.enter(depth)
        if (source.isDirectory) {
            val directoryPath = if (entryPath.endsWith("/")) entryPath else "$entryPath/"
            zip.putNextEntry(ZipEntry(directoryPath))
            zip.closeEntry()
            source.listFiles().forEach { child ->
                val childName = child.name ?: throw IOException("Document has no name")
                zipDocument(child, zip, "$directoryPath$childName", guard, depth + 1)
            }
        } else {
            zip.putNextEntry(ZipEntry(entryPath))
            resolver.openInputStream(source.uri).use { input ->
                if (input == null) throw IOException("Cannot read source file")
                val buffer = ByteArray(64 * 1024)
                while (true) {
                    val count = input.read(buffer)
                    if (count < 0) break
                    guard.addBytes(count)
                    zip.write(buffer, 0, count)
                }
            }
            zip.closeEntry()
        }
    }

    fun openInput(uri: Uri) = resolver.openInputStream(uri) ?: throw IOException("No input stream from provider")
    fun openOutput(uri: Uri) = resolver.openOutputStream(uri, "wt") ?: throw IOException("No output stream from provider")

    private fun isTreeRoot(treeUri: Uri, documentUri: Uri): Boolean {
        val rootDocumentUri = DocumentFile.fromTreeUri(context, treeUri)?.uri?.toString()
        return isSafTreeRoot(rootDocumentUri, documentUri.toString())
    }

    private fun findParent(treeUri: Uri, documentUri: Uri): DocumentFile? {
        val tree = DocumentFile.fromTreeUri(context, treeUri) ?: return null
        if (documentUri == treeUri || tree.uri == documentUri) return null

        fun find(parent: DocumentFile, depth: Int): DocumentFile? {
            if (depth > 128 || !parent.isDirectory) return null
            for (child in parent.listFiles()) {
                if (child.uri == documentUri) return parent
                if (child.isDirectory) find(child, depth + 1)?.let { return it }
            }
            return null
        }
        return find(tree, 0)
    }

    private fun resolve(treeUri: Uri, documentUri: Uri): DocumentFile? {
        val tree = DocumentFile.fromTreeUri(context, treeUri) ?: return null
        if (documentUri == treeUri || tree.uri == documentUri) return tree
        // Keep TreeDocumentFile instances while walking: SingleDocumentFile cannot enumerate children.
        fun find(parent: DocumentFile, target: Uri, depth: Int): DocumentFile? {
            if (depth > 128 || !parent.isDirectory) return null
            for (child in parent.listFiles()) {
                if (child.uri == target) return child
                if (child.isDirectory) find(child, target, depth + 1)?.let { return it }
            }
            return null
        }
        return find(tree, documentUri, 0)
    }

    private fun copyDocument(
        source: DocumentFile,
        destination: DocumentFile,
        name: String,
        guard: SafCopyGuard = SafCopyGuard(),
        depth: Int = 0,
    ): DocumentFile {
        guard.enter(depth)
        if (source.isDirectory) {
            val target = destination.createDirectory(name) ?: throw IOException("Cannot create directory")
            try {
                source.listFiles().forEach { child ->
                    copyDocument(child, target, child.name.orEmpty(), guard, depth + 1)
                }
                return target
            } catch (error: Exception) {
                target.delete()
                throw error
            }
        }
        val target = destination.createFile(source.type ?: "application/octet-stream", name)
            ?: throw IOException("Cannot create file")
        try {
            resolver.openInputStream(source.uri).use { input ->
                if (input == null) throw IOException("Cannot read source")
                resolver.openOutputStream(target.uri, "w").use { output ->
                    if (output == null) throw IOException("Cannot write destination")
                    val buffer = ByteArray(64 * 1024)
                    while (true) {
                        val count = input.read(buffer)
                        if (count < 0) break
                        guard.addBytes(count)
                        output.write(buffer, 0, count)
                    }
                }
            }
            return target
        } catch (error: Exception) {
            target.delete()
            throw error
        }
    }

    private fun availableName(parent: DocumentFile, requested: String, rename: Boolean): String? {
        if (parent.findFile(requested) == null) return requested
        if (!rename) return null
        val dot = requested.lastIndexOf('.')
        val stem = if (dot > 0) requested.substring(0, dot) else requested
        val extension = if (dot > 0) requested.substring(dot) else ""
        for (index in 1..9999) {
            val candidate = "$stem ($index)$extension"
            if (parent.findFile(candidate) == null) return candidate
        }
        return null
    }

    private fun isDescendant(candidate: DocumentFile, ancestor: DocumentFile): Boolean {
        // SAF providers do not consistently expose parentFile for child document URIs.
        // Walk the selected tree instead of relying on filesystem-style parent paths.
        fun contains(folder: DocumentFile, target: Uri, depth: Int): Boolean {
            if (depth > 128) return false
            return folder.listFiles().any { child ->
                child.uri == target || (child.isDirectory && contains(child, target, depth + 1))
            }
        }
        return candidate.uri == ancestor.uri ||
            (ancestor.isDirectory && contains(ancestor, candidate.uri, 0))
    }

    companion object {
        /** A single display name only: reject separators, dot segments and surrounding whitespace. */
        fun isValidName(name: String): Boolean =
            name.isNotBlank() && name != "." && name != ".." && name.trim() == name &&
                name.none { it == '/' || it == '\\' || it == '\u0000' }
    }
}

/** Validates ZIP entry paths before creating documents through SAF. */
internal fun safeZipSegments(rawName: String): List<String>? {
    if (rawName.startsWith("/") || rawName.startsWith("\\") || rawName.contains('\\')) return null
    val normalized = rawName.trimEnd('/')
    if (normalized.isBlank()) return null
    val segments = normalized.split('/')
    if (segments.any { it.isBlank() || it == "." || it == ".." || it.contains(':') || it.contains('\u0000') }) return null
    return segments
}


/** Copies or drains one ZIP entry while counting actual expanded bytes (including directory payloads). */
internal fun drainZipEntryPayload(
    zip: ZipInputStream,
    output: OutputStream?,
    previousBytes: Long,
    maxBytes: Long = 1_073_741_824L,
): Long {
    var totalBytes = previousBytes
    val buffer = ByteArray(64 * 1024)
    while (true) {
        val count = zip.read(buffer)
        if (count < 0) break
        totalBytes += count.toLong()
        if (totalBytes > maxBytes) throw IOException("Extracted data exceeds the configured limit")
        output?.write(buffer, 0, count)
    }
    return totalBytes
}
