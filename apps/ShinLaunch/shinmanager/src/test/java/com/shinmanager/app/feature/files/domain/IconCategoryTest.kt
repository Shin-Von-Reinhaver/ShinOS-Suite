package com.shinmanager.app.feature.files.domain

import org.junit.Assert.assertEquals
import org.junit.Test

class IconCategoryTest {
    @Test
    fun categoryFollowsExtensionAndIgnoresCase() {
        assertEquals(IconCategory.IMAGE, IconCategory.of("Foto.JPG", false))
        assertEquals(IconCategory.APK, IconCategory.of("app.apk", false))
        assertEquals(IconCategory.OTHER, IconCategory.of("tanpa-ekstensi", false))
        assertEquals(IconCategory.FOLDER, IconCategory.of("arsip.zip", true))
    }
}
