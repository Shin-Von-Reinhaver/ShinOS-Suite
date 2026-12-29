package com.shinvonreinhaver.keyboard.data

/** Aturan hapus otomatis riwayat clipboard (privasi). Item yang disematkan tidak pernah dihapus otomatis. */
object ClipPolicy {
    /** Pilihan lama simpan dalam menit; 0 = tidak pernah dihapus otomatis. */
    val retentionOptions = listOf(0, 60, 360, 1440, 10080)
    val retentionLabels = listOf("Tidak", "1 jam", "6 jam", "1 hari", "7 hari")

    fun isExpired(item: ClipItem, nowMs: Long, retentionMin: Int): Boolean {
        if (retentionMin <= 0 || item.pinned || item.time > nowMs) return false
        val retentionMs = retentionMin.toLong() * 60_000L
        // Saturate the cutoff to avoid overflow for unusual clocks or imported timestamps.
        val cutoff = if (nowMs < Long.MIN_VALUE + retentionMs) Long.MIN_VALUE else nowMs - retentionMs
        return item.time < cutoff
    }

    fun prune(items: List<ClipItem>, nowMs: Long, retentionMin: Int): List<ClipItem> =
        items.filterNot { isExpired(it, nowMs, retentionMin) }

    fun optionIndex(retentionMin: Int): Int = retentionOptions.indexOf(retentionMin).let { if (it < 0) 0 else it }
}
