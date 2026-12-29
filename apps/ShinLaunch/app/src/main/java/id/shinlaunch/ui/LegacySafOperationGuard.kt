package id.shinlaunch.ui

import java.io.IOException

/**
 * Bounds legacy SAF copy, archive creation, and extraction work.
 * The guard is deliberately platform-independent so its limits can be regression-tested on the JVM.
 */
internal class LegacySafOperationGuard(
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

    var bytes: Long = 0L
        private set

    fun enter(depth: Int) {
        if (depth < 0 || depth > maxDepth) {
            throw IOException("Folder nesting exceeds $maxDepth levels")
        }
        if (entries >= maxEntries) {
            throw IOException("Operation contains more than $maxEntries items")
        }
        entries++
    }

    fun addBytes(count: Int) {
        if (count <= 0) return
        val amount = count.toLong()
        if (amount > maxBytes - bytes) {
            throw IOException("Operation data exceeds $maxBytes bytes")
        }
        bytes += amount
    }

    companion object {
        const val DEFAULT_MAX_ENTRIES = 10_000
        const val DEFAULT_MAX_DEPTH = 64
        const val DEFAULT_MAX_BYTES = 1_073_741_824L
    }
}
