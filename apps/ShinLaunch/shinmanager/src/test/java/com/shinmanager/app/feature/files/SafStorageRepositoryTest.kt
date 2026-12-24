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
}
