package com.shinmanager.app.feature.files

import android.net.Uri
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

data class SafSearchMatch(val entry: SafEntry, val parentPath: List<Uri>)

data class SafSearchSummary(
    val matches: List<SafSearchMatch>,
    val scannedEntries: Int,
    val inaccessibleDirectories: Int,
    val truncated: Boolean,
)

/** Bounded recursive search. Invoke from Dispatchers.IO. */
suspend fun SafStorageRepository.searchRecursively(
    treeUri: Uri,
    startUri: Uri,
    query: String,
    maxEntries: Int = 5_000,
    maxDepth: Int = 32,
    showHidden: Boolean = false,
): SafResult<SafSearchSummary> {
    val normalizedQuery = query.trim()
    if (normalizedQuery.length < 2 || maxEntries < 1 || maxDepth < 0) {
        return SafResult.Success(SafSearchSummary(emptyList(), 0, 0, false))
    }
    val matches = mutableListOf<SafSearchMatch>()
    val visited = mutableSetOf<String>()
    var scanned = 0
    var inaccessible = 0
    var truncated = false
    var rootFailure: SafResult.Failure? = null

    suspend fun visit(directoryUri: Uri, parentPath: List<Uri>, depth: Int, isRoot: Boolean) {
        currentCoroutineContext().ensureActive()
        if (depth > maxDepth || scanned >= maxEntries) {
            truncated = true
            return
        }
        if (!visited.add(directoryUri.toString())) return
        when (val listing = list(treeUri, directoryUri, showHidden)) {
            is SafResult.Failure -> if (isRoot) rootFailure = listing else inaccessible++
            is SafResult.Success -> for (entry in listing.value) {
                // Providers can return thousands of files in one directory; cancellation must
                // be observed between entries, not only when descending into subdirectories.
                currentCoroutineContext().ensureActive()
                if (scanned >= maxEntries) {
                    truncated = true
                    break
                }
                scanned++
                if (matchesSafSearchName(entry.name, normalizedQuery)) {
                    matches += SafSearchMatch(entry, parentPath)
                }
                if (entry.isDirectory) {
                    if (depth >= maxDepth) truncated = true
                    else visit(entry.uri, parentPath + entry.uri, depth + 1, false)
                }
            }
        }
    }

    visit(startUri, listOf(startUri), 0, true)
    rootFailure?.let { return it }
    return SafResult.Success(SafSearchSummary(matches, scanned, inaccessible, truncated))
}

internal fun matchesSafSearchName(name: String, query: String): Boolean =
    query.trim().length >= 2 && name.contains(query.trim(), ignoreCase = true)
