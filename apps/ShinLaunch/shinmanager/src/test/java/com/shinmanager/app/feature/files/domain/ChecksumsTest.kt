package com.shinmanager.app.feature.files.domain

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class ChecksumsTest {

    @get:Rule
    val tmp = TemporaryFolder()

    private fun fileWith(text: String): File = tmp.newFile().also { it.writeText(text) }

    @Test
    fun knownVectorsForAbc() {
        val r = Checksums.compute(fileWith("abc"))!!
        assertEquals("900150983cd24fb0d6963f7d28e17f72", r[ChecksumAlgorithm.MD5])
        assertEquals("a9993e364706816aba3e25717850c26c9cd0d89d", r[ChecksumAlgorithm.SHA1])
        assertEquals(
            "ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad",
            r[ChecksumAlgorithm.SHA256],
        )
        assertEquals(
            "ddaf35a193617abacc417349ae20413112e6fa4e89a97ea20a9eeee64b55d39a" +
                "2192992a274fc1a836ba3c23a3feebbd454d4423643ce80e2a9ac94fa54ca49f",
            r[ChecksumAlgorithm.SHA512],
        )
        assertEquals("352441c2", r[ChecksumAlgorithm.CRC32])
    }

    @Test
    fun emptyFileHasKnownSha256() {
        val r = Checksums.compute(fileWith(""))!!
        assertEquals(
            "e3b0c44298fc1c149afbf4c8996fb92427ae41e4649b934ca495991b7852b855",
            r[ChecksumAlgorithm.SHA256],
        )
        assertEquals("00000000", r[ChecksumAlgorithm.CRC32])
    }

    @Test
    fun cancellationReturnsNull() {
        assertNull(Checksums.compute(fileWith("abc")) { false })
    }

    @Test
    fun missingFileReturnsNull() {
        assertNull(Checksums.compute(File(tmp.root, "tidak-ada")))
    }

    @Test
    fun folderStatsCountsRecursivelyWithoutFollowingLinks() {
        val root = tmp.newFolder()
        File(root, "a.txt").writeText("12345")
        val sub = File(root, "sub").also { it.mkdir() }
        File(sub, "b.txt").writeText("123")
        File(sub, "deep").mkdir()

        val stats = FolderStatsCalculator.compute(root)!!

        assertEquals(8L, stats.totalBytes)
        assertEquals(2, stats.files)
        assertEquals(2, stats.folders)
    }

    @Test
    fun folderStatsCancellationReturnsNull() {
        assertNull(FolderStatsCalculator.compute(tmp.newFolder()) { false })
    }

    @Test
    fun selectionSelectAllAndInvert() {
        val root = tmp.newFolder()
        val entries = listOf("a", "b", "c").map {
            val f = File(root, it).also { f -> f.writeText("x") }
            FileEntry(f, it, false, 1, 0)
        }
        val all = SelectionLogic.selectAll(entries)
        assertEquals(3, all.size)

        val selectedA = setOf(entries[0].path)
        assertEquals(setOf(entries[1].path, entries[2].path), SelectionLogic.invert(entries, selectedA))
        assertEquals(emptySet<String>(), SelectionLogic.invert(entries, all))
    }
    @Test
    fun folderStatsRejectsNonDirectoryAndSymlinkRoot() {
        assertNull(FolderStatsCalculator.compute(fileWith("not a folder")))

        val target = tmp.newFolder("stats-target")
        val link = File(tmp.root, "stats-link")
        try {
            java.nio.file.Files.createSymbolicLink(link.toPath(), target.toPath())
        } catch (e: Exception) {
            org.junit.Assume.assumeNoException(e)
        }
        assertNull(FolderStatsCalculator.compute(link))
    }

}
