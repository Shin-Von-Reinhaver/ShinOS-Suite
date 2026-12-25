package com.shinmanager.app.feature.files

import java.util.Locale

internal object SafMetadataFormatter {
    fun formatSize(bytes: Long): String {
        if (bytes < 0L) return "Tidak diketahui"
        if (bytes < 1024L) return "$bytes B"
        val units = arrayOf("KiB", "MiB", "GiB", "TiB")
        var value = bytes.toDouble()
        var unit = -1
        do {
            value /= 1024.0
            unit++
        } while (value >= 1024.0 && unit < units.lastIndex)
        return String.format(Locale.ROOT, "%.1f %s", value, units[unit])
    }
}
