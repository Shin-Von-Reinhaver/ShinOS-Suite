package com.shinmanager.app.feature.files

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.IOException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Test

class ApkInstallIoGuardTest {
    @Test
    fun sumsApkSizesWithoutLongOverflow() {
        assertEquals(15L, checkedApkSetSize(listOf(5L, 10L)))
        assertNull(checkedApkSetSize(listOf(Long.MAX_VALUE, 1L)))
        assertNull(checkedApkSetSize(listOf(-1L)))
    }

    @Test
    fun copiesExactlyTheDeclaredApkSize() {
        val output = ByteArrayOutputStream()
        copyApkBytesExactly(ByteArrayInputStream(byteArrayOf(1, 2, 3)), output, 3L)
        assertEquals(listOf<Byte>(1, 2, 3), output.toByteArray().toList())
    }

    @Test
    fun rejectsApkGrowthAndTruncationDuringInstall() {
        assertThrows(IOException::class.java) {
            copyApkBytesExactly(ByteArrayInputStream(byteArrayOf(1, 2, 3)), ByteArrayOutputStream(), 2L)
        }
        assertThrows(IOException::class.java) {
            copyApkBytesExactly(ByteArrayInputStream(byteArrayOf(1, 2)), ByteArrayOutputStream(), 3L)
        }
    }
}
