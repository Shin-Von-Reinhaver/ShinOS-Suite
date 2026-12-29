package com.shinmanager.app.feature.files.domain

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeNoException
import java.nio.file.Files
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class FolderCompareTest {

    @get:Rule
    val tmp = TemporaryFolder()

    private lateinit var left: File
    private lateinit var right: File

    @Before
    fun setUp() {
        left = tmp.newFolder("kiri")
        right = tmp.newFolder("kanan")
    }

    private fun write(root: File, path: String, text: String) {
        File(root, path).also { it.parentFile!!.mkdirs() }.writeText(text)
    }

    private fun statuses(r: CompareReport) = r.entries.associate { it.relativePath to it.status }

    @Test
    fun reportsOnlyLeftOnlyRightSameAndDifferent() {
        write(left, "sama.txt", "isi")
        write(right, "sama.txt", "isi")
        write(left, "beda.txt", "aaaa")
        write(right, "beda.txt", "bbbb") // ukuran sama, isi beda
        write(left, "kiri.txt", "x")
        write(right, "sub/kanan.txt", "y")

        val r = FolderCompare.compare(left, right)

        assertEquals(
            mapOf(
                "sama.txt" to CompareStatus.SAME,
                "beda.txt" to CompareStatus.DIFFERENT,
                "kiri.txt" to CompareStatus.ONLY_LEFT,
                "sub" to CompareStatus.ONLY_RIGHT,
                "sub/kanan.txt" to CompareStatus.ONLY_RIGHT,
            ),
            statuses(r),
        )
        assertEquals(1, r.count(CompareStatus.SAME))
        assertEquals(2, r.count(CompareStatus.ONLY_RIGHT))
    }

    @Test
    fun sizeOnlyModeMissesSameSizeDifferences() {
        write(left, "a.txt", "aaaa")
        write(right, "a.txt", "bbbb")

        assertEquals(CompareStatus.SAME, statuses(FolderCompare.compare(left, right, contentCompare = false))["a.txt"])
        assertEquals(CompareStatus.DIFFERENT, statuses(FolderCompare.compare(left, right, contentCompare = true))["a.txt"])
    }

    @Test
    fun differentSizesAreDifferentInBothModes() {
        write(left, "a.txt", "pendek")
        write(right, "a.txt", "lebih panjang")
        assertEquals(CompareStatus.DIFFERENT, statuses(FolderCompare.compare(left, right, false))["a.txt"])
    }

    @Test
    fun largeFilesDifferingLateAreDetected() {
        val big = "x".repeat(200_000)
        write(left, "b.bin", big)
        write(right, "b.bin", big.dropLast(1) + "y")
        assertEquals(CompareStatus.DIFFERENT, statuses(FolderCompare.compare(left, right))["b.bin"])

        write(left, "c.bin", big)
        write(right, "c.bin", big)
        assertEquals(CompareStatus.SAME, statuses(FolderCompare.compare(left, right))["c.bin"])
    }

    @Test
    fun typeMismatchAndEmptyFolders() {
        File(left, "x").mkdir()
        write(right, "x", "file")
        File(left, "kosong").mkdir()

        val s = statuses(FolderCompare.compare(left, right))

        assertEquals(CompareStatus.TYPE_MISMATCH, s["x"])
        assertEquals(CompareStatus.ONLY_LEFT, s["kosong"])
    }

    @Test
    fun rejectsNonDirectoryRootsWithoutFollowingLinks() {
        val regularFile = tmp.newFile("not-a-folder")
        assertTrue(FolderCompare.compare(regularFile, right).invalidRoots)

        val link = File(tmp.root, "linked-folder")
        try {
            Files.createSymbolicLink(link.toPath(), left.toPath())
        } catch (error: Exception) {
            assumeNoException(error)
        }
        assertTrue(FolderCompare.compare(link, right).invalidRoots)
    }

    @Test
    fun cancellationIsReported() {
        write(left, "a.txt", "x")
        val r = FolderCompare.compare(left, right) { false }
        assertTrue(r.cancelled)
    }
}
