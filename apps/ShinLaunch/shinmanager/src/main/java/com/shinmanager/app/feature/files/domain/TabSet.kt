package com.shinmanager.app.feature.files.domain

/**
 * Tab per panel. Murni data: tab hanya menyimpan path; tab latar belakang tidak memegang memori daftar file.
 * Invarian: [paths] tidak pernah kosong dan [active] selalu valid.
 */
data class TabSet(
    val paths: List<String>,
    val active: Int = 0,
    val closed: List<String> = emptyList(),
) {
    init {
        require(paths.isNotEmpty()) { "TabSet tidak boleh kosong" }
        require(active in paths.indices) { "Indeks tab aktif tidak valid" }
    }

    val current: String get() = paths[active]

    fun navigate(path: String): TabSet =
        copy(paths = paths.mapIndexed { i, p -> if (i == active) path else p })

    fun openNew(path: String = current): TabSet =
        copy(paths = paths + path, active = paths.size)

    fun select(index: Int): TabSet = if (index in paths.indices) copy(active = index) else this

    /** Menutup tab; tab terakhir tidak bisa ditutup. Tab yang ditutup dicatat (maks. 10) untuk dibuka kembali. */
    fun close(index: Int = active): TabSet {
        if (paths.size == 1 || index !in paths.indices) return this
        val remaining = paths.filterIndexed { i, _ -> i != index }
        val newActive = when {
            index < active -> active - 1
            index == active -> minOf(active, remaining.lastIndex)
            else -> active
        }
        return copy(paths = remaining, active = newActive, closed = (closed + paths[index]).takeLast(MAX_CLOSED))
    }

    fun reopenClosed(): TabSet {
        val last = closed.lastOrNull() ?: return this
        return copy(paths = paths + last, active = paths.size, closed = closed.dropLast(1))
    }

    companion object {
        const val MAX_CLOSED = 10
    }
}
