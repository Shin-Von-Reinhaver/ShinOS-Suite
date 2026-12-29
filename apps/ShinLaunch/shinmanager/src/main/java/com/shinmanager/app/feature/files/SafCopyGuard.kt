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
    init {
        require(maxEntries > 0) { "maxEntries must be positive" }
        require(maxDepth >= 0) { "maxDepth must not be negative" }
        require(maxBytes >= 0L) { "maxBytes must not be negative" }
    }

    var entries: Int = 0
        private set
    var bytes: Long = 0
        private set

    fun enter(depth: Int) {
        if (depth < 0 || depth > maxDepth) {
            throw IOException("Folder nesting must be between 0 and $maxDepth levels")
        }
        // Check before incrementing: entries + 1 could overflow when maxEntries is Int.MAX_VALUE.
        if (entries >= maxEntries) throw IOException("Copy contains more than $maxEntries items")
        entries++
    }

    fun addBytes(count: Int) {
        if (count <= 0) return
        val amount = count.toLong()
        // Compare before adding so a large configured budget cannot be bypassed by Long overflow.
        if (amount > maxBytes - bytes) {
            throw IOException("Copied data exceeds $maxBytes bytes")
        }
        bytes += amount
    }

    companion object {
        const val DEFAULT_MAX_ENTRIES = 10_000
        const val DEFAULT_MAX_DEPTH = 64
        const val DEFAULT_MAX_BYTES = 2_147_483_648L
    }
}
