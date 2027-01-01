package com.shinmanager.app.feature.files.domain

/** Membaca pilihan halaman seperti "1-3, 5". Urutan dipertahankan; null bila tidak valid. */
object PageRange {
    fun parse(input: String, pageCount: Int): List<Int>? {
        val pages = LinkedHashSet<Int>()
        for (part in input.split(',')) {
            val bounds = part.split('-').map { it.trim().toIntOrNull() ?: return null }
            if (bounds.size > 2) return null
            val first = bounds.first()
            val last = bounds.last()
            if (first < 1 || last > pageCount || first > last) return null
            pages.addAll(first..last)
        }
        return pages.toList()
    }
}
