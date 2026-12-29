package com.shinmanager.app.feature.files.domain

import java.io.File
import java.io.FileOutputStream
import java.util.zip.GZIPOutputStream
import org.apache.commons.compress.archivers.tar.TarArchiveEntry
import org.apache.commons.compress.archivers.tar.TarArchiveOutputStream
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class AdvancedArchiveEngineTest {
    @get:Rule
    val tmp = TemporaryFolder()

    private fun fixtureTree(): File {
        val root = tmp.newFolder("source")
        File(root, "nested").mkdirs()
        File(root, "hello.txt").writeText("ShinManager offline archive")
        File(root, "nested/data.bin").writeBytes(ByteArray(4096) { (it * 13).toByte() })
        return root
    }

    @Test
    fun rejectsInvalidArchiveLimits() {
        org.junit.Assert.assertThrows(IllegalArgumentException::class.java) {
            AdvancedArchiveLimits(maxEntries = 0)
        }
        org.junit.Assert.assertThrows(IllegalArgumentException::class.java) {
            AdvancedArchiveLimits(maxTotalBytes = -1)
        }
        org.junit.Assert.assertThrows(IllegalArgumentException::class.java) {
            AdvancedArchiveLimits(maxDepth = -1)
        }
    }

    @Test
    fun tarGzipRoundTripPreservesFiles() {
        val source = fixtureTree()
        val archive = File(tmp.root, "backup.tar.gz")
        val destination = File(tmp.root, "restored").apply { mkdir() }

        val created = AdvancedArchiveEngine.create(listOf(source), archive, AdvancedArchiveFormat.TAR_GZ)
        val extracted = AdvancedArchiveEngine.extract(archive, destination)

        assertEquals(null, created.aborted)
        assertEquals(null, extracted.aborted)
        assertEquals("ShinManager offline archive", File(destination, "source/hello.txt").readText())
        assertArrayEquals(
            File(source, "nested/data.bin").readBytes(),
            File(destination, "source/nested/data.bin").readBytes(),
        )
    }

    @Test
    fun sevenZipRoundTripPreservesFiles() {
        val source = fixtureTree()
        val archive = File(tmp.root, "backup.7z")
        val destination = File(tmp.root, "restored").apply { mkdir() }

        val created = AdvancedArchiveEngine.create(listOf(source), archive, AdvancedArchiveFormat.SEVEN_ZIP)
        val extracted = AdvancedArchiveEngine.extract(archive, destination)

        assertEquals(null, created.aborted)
        assertEquals(null, extracted.aborted)
        assertArrayEquals(
            File(source, "nested/data.bin").readBytes(),
            File(destination, "source/nested/data.bin").readBytes(),
        )
    }

    @Test
    fun tarPathTraversalIsReportedAndNeverWritesOutsideDestination() {
        val archive = File(tmp.root, "unsafe.tar")
        TarArchiveOutputStream(FileOutputStream(archive)).use { tar ->
            val payload = "escape".toByteArray()
            val entry = TarArchiveEntry("../escape.txt").apply { size = payload.size.toLong() }
            tar.putArchiveEntry(entry)
            tar.write(payload)
            tar.closeArchiveEntry()
        }
        val destination = File(tmp.root, "restored").apply { mkdir() }

        val report = AdvancedArchiveEngine.extract(archive, destination)

        assertTrue(report.issues.any { it.problem == ArchiveProblem.UNSAFE_PATH })
        assertFalse(File(tmp.root, "escape.txt").exists())
    }
    @Test
    fun archiveCreationAndExtractionEnforceNestingLimit() {
        val source = tmp.newFolder("deep-source")
        var cursor = source
        repeat(40) {
            cursor = File(cursor, "d").apply { mkdir() }
        }
        File(cursor, "leaf.txt").writeText("bounded")

        val output = File(tmp.root, "deep.tar")
        val created = AdvancedArchiveEngine.create(
            listOf(source),
            output,
            AdvancedArchiveFormat.TAR,
            limits = AdvancedArchiveLimits(maxDepth = 16),
        )
        assertEquals(ArchiveProblem.TOO_MANY_ENTRIES, created.aborted)
        assertFalse(output.exists())

        val archive = File(tmp.root, "deep-input.tar")
        TarArchiveOutputStream(FileOutputStream(archive)).use { tar ->
            val entryName = (List(17) { "d" } + "leaf.txt").joinToString("/")
            val payload = "bounded".toByteArray()
            tar.putArchiveEntry(TarArchiveEntry(entryName).apply { size = payload.size.toLong() })
            tar.write(payload)
            tar.closeArchiveEntry()
        }
        val destination = File(tmp.root, "deep-restored").apply { mkdir() }
        val extracted = AdvancedArchiveEngine.extract(
            archive,
            destination,
            limits = AdvancedArchiveLimits(maxDepth = 16),
        )
        assertEquals(ArchiveProblem.TOO_MANY_ENTRIES, extracted.aborted)
        assertTrue(destination.list().isNullOrEmpty())
    }

    @Test
    fun archiveByteBudgetAbortsCreationAndExtractionAtomically() {
        val source = tmp.newFolder("large-source")
        File(source, "payload.bin").writeBytes(ByteArray(4096) { 7 })

        val output = File(tmp.root, "limited.tar")
        val created = AdvancedArchiveEngine.create(
            listOf(source),
            output,
            AdvancedArchiveFormat.TAR,
            limits = AdvancedArchiveLimits(maxTotalBytes = 1024),
        )
        assertEquals(ArchiveProblem.TOO_LARGE, created.aborted)
        assertFalse(output.exists())

        val archive = File(tmp.root, "input.tar")
        TarArchiveOutputStream(FileOutputStream(archive)).use { tar ->
            val payload = ByteArray(4096) { 9 }
            tar.putArchiveEntry(TarArchiveEntry("payload.bin").apply { size = payload.size.toLong() })
            tar.write(payload)
            tar.closeArchiveEntry()
        }
        val destination = File(tmp.root, "limited-restored").apply { mkdir() }
        val extracted = AdvancedArchiveEngine.extract(
            archive,
            destination,
            limits = AdvancedArchiveLimits(maxTotalBytes = 1024),
        )
        assertEquals(ArchiveProblem.TOO_LARGE, extracted.aborted)
        assertTrue(destination.list().isNullOrEmpty())
    }

}
