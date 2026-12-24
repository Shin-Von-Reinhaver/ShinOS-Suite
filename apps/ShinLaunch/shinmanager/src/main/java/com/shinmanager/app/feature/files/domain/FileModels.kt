package com.shinmanager.app.feature.files.domain

import java.io.File

data class FileEntry(
    val file: File,
    val name: String,
    val isDirectory: Boolean,
    val size: Long,
    val lastModified: Long,
) {
    val path: String get() = file.absolutePath
    val extension: String
        get() = if (isDirectory) "" else name.substringAfterLast('.', "").lowercase()
}

enum class SortField { NAME, SIZE, DATE, TYPE }

data class SortSpec(val field: SortField = SortField.NAME, val ascending: Boolean = true)

enum class ListFailure { NOT_FOUND, NOT_A_DIRECTORY, ACCESS_DENIED }

sealed interface ListResult {
    data class Success(val entries: List<FileEntry>) : ListResult
    data class Failure(val reason: ListFailure) : ListResult
}

/** Membaca isi folder. Murni java.io sehingga bisa diuji di JVM. Folder selalu di atas file. */
object FileLister {

    fun list(dir: File, showHidden: Boolean, sort: SortSpec): ListResult {
        if (!dir.exists()) return ListResult.Failure(ListFailure.NOT_FOUND)
        if (!dir.isDirectory) return ListResult.Failure(ListFailure.NOT_A_DIRECTORY)
        val children = dir.listFiles() ?: return ListResult.Failure(ListFailure.ACCESS_DENIED)
        val entries = children
            .filter { showHidden || !it.name.startsWith(".") }
            .map {
                val isDir = it.isDirectory
                FileEntry(
                    file = it,
                    name = it.name,
                    isDirectory = isDir,
                    size = if (isDir) 0L else it.length(),
                    lastModified = it.lastModified(),
                )
            }
        return ListResult.Success(entries.sortedWith(comparator(sort)))
    }

    fun comparator(sort: SortSpec): Comparator<FileEntry> {
        val byName: Comparator<FileEntry> = compareBy(String.CASE_INSENSITIVE_ORDER) { it.name }
        val base: Comparator<FileEntry> = when (sort.field) {
            SortField.NAME -> byName
            SortField.SIZE -> compareBy<FileEntry> { it.size }.then(byName)
            SortField.DATE -> compareBy<FileEntry> { it.lastModified }.then(byName)
            SortField.TYPE -> compareBy<FileEntry, String>(String.CASE_INSENSITIVE_ORDER) { it.extension }.then(byName)
        }
        val directed = if (sort.ascending) base else base.reversed()
        return compareByDescending<FileEntry> { it.isDirectory }.then(directed)
    }
}
