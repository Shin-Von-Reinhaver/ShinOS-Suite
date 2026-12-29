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


    @Test fun extractionByteBudgetCannotOverflowLong() {
        val bytes = ByteArrayOutputStream().also { output ->
            ZipOutputStream(output).use { zip ->
                zip.putNextEntry(ZipEntry("payload.bin"))
                zip.write(byteArrayOf(1, 2, 3))
                zip.closeEntry()
            }
        }.toByteArray()
        val zip = ZipInputStream(ByteArrayInputStream(bytes))
        zip.nextEntry
        val error = runCatching {
            drainZipEntryPayload(zip, null, previousBytes = Long.MAX_VALUE, maxBytes = Long.MAX_VALUE)
        }.exceptionOrNull()
        assertTrue(error is IOException)
        zip.close()
    }

    @Test fun extractionByteBudgetRejectsInvalidCounters() {
        val emptyZip = ZipInputStream(ByteArrayInputStream(byteArrayOf()))
        assertTrue(runCatching {
            drainZipEntryPayload(emptyZip, null, previousBytes = -1L, maxBytes = 10L)
        }.exceptionOrNull() is IOException)
        assertTrue(runCatching {
            drainZipEntryPayload(emptyZip, null, previousBytes = 11L, maxBytes = 10L)
        }.exceptionOrNull() is IOException)
        emptyZip.close()
    }


    @Test fun safOperationMapsRevokedPermissionsToAccessRevoked() {
        val cause = SecurityException("persisted grant revoked")
        val result = safOperation<String> { throw cause }
        assertTrue(result is SafResult.Failure)
        result as SafResult.Failure
        assertTrue(result.reason == SafFailure.ACCESS_REVOKED)
        assertTrue(result.cause === cause)
    }

    @Test fun safOperationMapsIoAndProviderErrorsToIoError() {
        val ioCause = IOException("provider read failed")
        val ioResult = safOperation<String> { throw ioCause }
        assertTrue(ioResult is SafResult.Failure)
        ioResult as SafResult.Failure
        assertTrue(ioResult.reason == SafFailure.IO_ERROR)
        assertTrue(ioResult.cause === ioCause)

        val providerCause = IllegalStateException("provider unavailable")
        val providerResult = safOperation<String> { throw providerCause }
        assertTrue(providerResult is SafResult.Failure)
        providerResult as SafResult.Failure
        assertTrue(providerResult.reason == SafFailure.IO_ERROR)
        assertTrue(providerResult.cause === providerCause)
    }

    @Test fun safOperationPreservesExistingResults() {
        val success = SafResult.Success("value")
        assertTrue(safOperation { success } === success)

        val failure = SafResult.Failure(SafFailure.NOT_FOUND)
        assertTrue(safOperation { failure } === failure)
    }

    @Test fun renameConflictIgnoresTheCurrentDocumentAndDetectsSiblingNames() {
        val siblings = listOf(
            "content://provider/document/1" to "report.txt",
            "content://provider/document/2" to "taken.txt",
        )

        assertFalse(isSafRenameConflict("content://provider/document/1", "report.txt", siblings))
        assertTrue(isSafRenameConflict("content://provider/document/1", "taken.txt", siblings))
        assertFalse(isSafRenameConflict("content://provider/document/1", "new.txt", siblings))
    }

}
