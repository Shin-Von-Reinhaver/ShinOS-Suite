package com.shinmanager.app.core.designsystem

import androidx.annotation.StringRes
import com.shinmanager.app.R

/** Pilihan tampilan. Custom theme (warna/radius/tipografi/transparansi) menyusul di tahap berikutnya. */
enum class ThemeMode(@StringRes val labelRes: Int) {
    FUTURISTIC_DARK(R.string.theme_futuristic_dark),
    MINIMALIST_LIGHT(R.string.theme_minimalist_light),
    GLASS(R.string.theme_glass),
    AMOLED(R.string.theme_amoled),
    DYNAMIC(R.string.theme_dynamic),
    ;

    companion object {
        val DEFAULT = FUTURISTIC_DARK

        /** Nilai tersimpan yang tidak dikenal (atau null) kembali ke [DEFAULT], bukan crash. */
        fun fromName(name: String?): ThemeMode =
            entries.firstOrNull { it.name == name } ?: DEFAULT
    }
}
