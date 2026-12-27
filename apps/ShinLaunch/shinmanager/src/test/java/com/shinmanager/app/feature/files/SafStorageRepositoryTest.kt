package com.shinmanager.app.feature.files

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SafStorageRepositoryTest {
    @Test fun moveGuardsRejectMovingTheGrantedTreeRoot() {
        val treeUri = "content://provider/tree/primary%3ADocuments"
        val rootDocumentUri = "$treeUri/document/primary%3ADocuments"
        val childDocumentUri = "$treeUri/document/primary%3ADocuments%2Fnotes.txt"
        assertTrue(isSafTreeRoot(rootDocumentUri, rootDocumentUri))
        assertFalse(isSafTreeRoot(rootDocumentUri, childDocumentUri))
        assertFalse(isSafTreeRoot(treeUri, rootDocumentUri))
        assertFalse(isSafTreeRoot(null, rootDocumentUri))
    }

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
        assertFalse(safeZipSegments("folder/\u0000name.txt") != null)
        assertFalse(safeZipSegments("/") != null)
    }

    @Test fun extractionCountsPayloadStoredInDirectoryEntries() {
        val bytes = ByteArrayOutputStream().also { output ->
            ZipOutputStream(output).use { zip ->
                zip.putNextEntry(ZipEntry("odd-directory/"))
                zip.write("123456".toByteArray())
                zip.closeEntry()
            }
        }.toByteArray()
        val zip = ZipInputStream(ByteArrayInputStream(bytes))
        zip.nextEntry
        val error = runCatching {
            drainZipEntryPayload(zip, null, previousBytes = 0L, maxBytes = 5L)
        }.exceptionOrNull()
        assertTrue(error is IOException)
        zip.close()
    }

}
