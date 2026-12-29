package com.shinmanager.app.feature.files

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SafZipListingReaderTest {
    private fun archive(vararg entries: Pair<String, String>): ByteArray {
        val bytes = ByteArrayOutputStream()
        ZipOutputStream(bytes).use { zip ->
            entries.forEach { (name, value) ->
                zip.putNextEntry(ZipEntry(name))
                zip.write(value.toByteArray())
                zip.closeEntry()
            }
        }
        return bytes.toByteArray()
    }

    @Test fun listsNamesAndCountsExpandedSizesWithoutExtracting() {
        val result = SafZipListingReader.read(
            ByteArrayInputStream(archive("docs/readme.txt" to "hello", "image.bin" to "123456")),
        )
        assertEquals(2, result.size)
        assertEquals("docs/readme.txt", result[0].name)
        assertEquals(5L, result[0].size)
        assertEquals(6L, result[1].size)
        assertTrue(result.none { it.isDirectory })
    }

    @Test fun enforcesEntryLimit() {
        val bytes = archive("one.txt" to "1", "two.txt" to "2")
        val error = runCatching {
            SafZipListingReader.read(ByteArrayInputStream(bytes), maxEntries = 1)
        }.exceptionOrNull()
        assertTrue(error is IOException)
    }

    @Test fun enforcesExpandedByteLimit() {
        val bytes = archive("large.txt" to "123456")
        val error = runCatching {
            SafZipListingReader.read(ByteArrayInputStream(bytes), maxExpandedBytes = 5)
        }.exceptionOrNull()
        assertTrue(error is IOException)
    }


    @Test fun expandedByteCounterRejectsLongOverflowAndInvalidState() {
        assertTrue(runCatching {
            nextZipExpandedByteTotal(Long.MAX_VALUE, 1, Long.MAX_VALUE)
        }.exceptionOrNull() is IOException)
        assertTrue(runCatching {
            nextZipExpandedByteTotal(-1L, 1, Long.MAX_VALUE)
        }.exceptionOrNull() is IOException)
        assertTrue(runCatching {
            nextZipExpandedByteTotal(6L, 0, 5L)
        }.exceptionOrNull() is IOException)
        assertEquals(Long.MAX_VALUE, nextZipExpandedByteTotal(Long.MAX_VALUE - 1, 1, Long.MAX_VALUE))
    }

    @Test fun countsPayloadStoredInDirectoryEntriesAgainstExpansionLimit() {
        val bytes = archive("odd-directory/" to "123456")
        val error = runCatching {
            SafZipListingReader.read(ByteArrayInputStream(bytes), maxExpandedBytes = 5)
        }.exceptionOrNull()
        assertTrue(error is IOException)
    }
}
