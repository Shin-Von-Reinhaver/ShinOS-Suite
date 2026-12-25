package com.shinmanager.app.feature.files

import java.io.IOException

/**
 * Bounds recursive SAF copies so a provider cannot trigger unbounded recursion,
 * document creation, or storage consumption.
 */
internal class SafCopyGuard(
    private val maxEntries: Int = DEFAULT_MAX_ENTRIES,
    private val maxDepth: Int = DEFAULT_MAX_DEPTH,
    private val maxBytes: Long = DEFAULT_MAX_BYTES,
) {
    var entries: Int = 0
        private set
    var bytes: Long = 0
        private set

    fun enter(depth: Int) {
        if (depth > maxDepth) throw IOException("Folder nesting exceeds $maxDepth levels")
        entries++
        if (entries > maxEntries) throw IOException("Copy contains more than $maxEntries items")
    }

    fun addBytes(count: Int) {
        if (count <= 0) return
        bytes += count.toLong()
        if (bytes > maxBytes) throw IOException("Copied data exceeds $maxBytes bytes")
    }

    companion object {
        const val DEFAULT_MAX_ENTRIES = 10_000
        const val DEFAULT_MAX_DEPTH = 64
        const val DEFAULT_MAX_BYTES = 2_147_483_648L
    }
}
