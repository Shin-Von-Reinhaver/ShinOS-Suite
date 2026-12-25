package com.shinmanager.app.feature.files

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SafStorageRepositoryTest {
    @Test fun acceptsOrdinaryFileAndFolderNames() {
        assertTrue(SafStorageRepository.isValidName("Documents"))
        assertTrue(SafStorageRepository.isValidName("report final.pdf"))
        assertTrue(SafStorageRepository.isValidName("foto_2026-12.jpg"))
    }

    @Test fun rejectsEmptyDotAndTraversalNames() {
        assertFalse(SafStorageRepository.isValidName(""))
        assertFalse(SafStorageRepository.isValidName("   "))
        assertFalse(SafStorageRepository.isValidName("."))
        assertFalse(SafStorageRepository.isValidName(".."))
        assertFalse(SafStorageRepository.isValidName("../private"))
        assertFalse(SafStorageRepository.isValidName("folder/file.txt"))
        assertFalse(SafStorageRepository.isValidName("folder\\\\file.txt"))
        assertFalse(SafStorageRepository.isValidName(" leading"))
        assertFalse(SafStorageRepository.isValidName("trailing "))
    }
    @Test fun acceptsSafeZipPathsAndDirectoryEntries() {
        assertTrue(safeZipSegments("folder/file.txt") == listOf("folder", "file.txt"))
        assertTrue(safeZipSegments("empty-folder/") == listOf("empty-folder"))
        assertTrue(safeZipSegments("readme.txt") == listOf("readme.txt"))
    }

    @Test fun rejectsZipSlipAndMalformedPaths() {
        assertFalse(safeZipSegments("../outside.txt") != null)
        assertFalse(safeZipSegments("folder/../../outside.txt") != null)
        assertFalse(safeZipSegments("/absolute.txt") != null)
        assertFalse(safeZipSegments("\\\\server\\share.txt") != null)
        assertFalse(safeZipSegments("folder\\file.txt") != null)
        assertFalse(safeZipSegments("C:/outside.txt") != null)
        assertFalse(safeZipSegments("./file.txt") != null)
        assertFalse(safeZipSegments("folder//file.txt") != null)
        assertFalse(safeZipSegments("/") != null)
    }

}
