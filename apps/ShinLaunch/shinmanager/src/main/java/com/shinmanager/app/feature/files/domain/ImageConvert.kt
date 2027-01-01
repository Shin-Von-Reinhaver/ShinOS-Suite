package com.shinmanager.app.feature.files.domain

/** Aturan murni konverter gambar. */
object ImageConvert {
    const val MAX_SIDE = 4096

    /** Batas lebih kecil untuk PDF: semua halaman ditahan di memori sampai file ditulis. */
    const val MAX_PDF_SIDE = 2048
    private val inputs = setOf("jpg", "jpeg", "png", "webp", "bmp", "gif", "heic", "heif")

    fun isInput(name: String): Boolean = name.substringAfterLast('.', "").lowercase() in inputs

    fun outputName(source: String, extension: String): String =
        source.substringBeforeLast('.').ifEmpty { source } + "." + extension

    /** Faktor pengecilan (pangkat dua) agar sisi terpanjang tidak melebihi [MAX_SIDE]. */
    fun sampleSize(width: Int, height: Int, maxSide: Int = MAX_SIDE): Int {
        var sample = 1
        while (maxOf(width, height) / sample > maxSide) sample *= 2
        return sample
    }
}
