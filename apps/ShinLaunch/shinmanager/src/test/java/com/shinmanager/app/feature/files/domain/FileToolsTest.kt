package com.shinmanager.app.feature.files.domain

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class FileToolsTest {

    @get:Rule
    val tmp = TemporaryFolder()

    private lateinit var root: File

    @Before
    fun setUp() {
        root = tmp.newFolder("root")
    }

    private fun write(path: String, text: String): File {
        val f = File(root, path)
        f.parentFile!!.mkdirs()
        f.writeText(text)
        return f
    }

    private fun names(o: SearchOutcome) = o.hits.map { it.file.name }.sorted()

    // ---------------- pencarian ----------------

    @Test
    fun nameSearchIsCaseInsensitiveByDefaultAndRecursive() {
        write("Catatan.txt", "x")
        write("sub/catatan-lama.md", "x")
        write("lain.txt", "x")

        assertEquals(listOf("Catatan.txt", "catatan-lama.md"), names(FileSearch.search(SearchQuery(root, name = "catatan"))))
        assertEquals(listOf("Catatan.txt"), names(FileSearch.search(SearchQuery(root, name = "Catatan", caseSensitive = true))))
    }

    @Test
    fun regexSearchAndInvalidPattern() {
        write("a1.txt", "x")
        write("b22.txt", "x")
        write("c.txt", "x")

        assertEquals(listOf("a1.txt", "b22.txt"), names(FileSearch.search(SearchQuery(root, name = "\\d+\\.txt$", regex = true))))
        val bad = FileSearch.search(SearchQuery(root, name = "([", regex = true))
        assertTrue(bad.invalidPattern)
        assertTrue(bad.hits.isEmpty())
    }

    @Test
    fun extensionAndSizeFilters() {
        write("a.txt", "1")
        write("b.md", "12345")
        write("c.md", "123456789")

        assertEquals(listOf("b.md", "c.md"), names(FileSearch.search(SearchQuery(root, extensions = setOf("md")))))
        assertEquals(listOf("c.md"), names(FileSearch.search(SearchQuery(root, minSize = 6))))
        assertEquals(listOf("a.txt", "b.md"), names(FileSearch.search(SearchQuery(root, maxSize = 5))))
    }

    @Test
    fun contentSearchSkipsBinaryAndHonorsCase() {
        write("a.txt", "Halo Dunia")
        write("b.txt", "tidak ada")
        File(root, "c.bin").writeBytes(byteArrayOf(0, 'H'.code.toByte(), 'a'.code.toByte(), 'l'.code.toByte(), 'o'.code.toByte()))

        assertEquals(listOf("a.txt"), names(FileSearch.search(SearchQuery(root, content = "halo"))))
        assertEquals(emptyList<String>(), names(FileSearch.search(SearchQuery(root, content = "halo", caseSensitive = true))))
    }

    @Test
    fun hiddenEntriesAreSkippedUnlessRequested() {
        write(".rahasia/x.txt", "x")
        write("y.txt", "x")

        assertEquals(listOf("y.txt"), names(FileSearch.search(SearchQuery(root, name = ".txt"))))
        assertEquals(listOf("x.txt", "y.txt"), names(FileSearch.search(SearchQuery(root, name = ".txt", includeHidden = true))))
    }

    @Test
    fun folderNamesCanMatch() {
        File(root, "Proyek").mkdir()
        val hits = FileSearch.search(SearchQuery(root, name = "proyek")).hits
        assertEquals(1, hits.size)
        assertTrue(hits[0].isDirectory)
    }

    @Test
    fun truncationAndCancellation() {
        repeat(5) { write("f$it.txt", "x") }
        val limited = FileSearch.search(SearchQuery(root, name = "f"), maxResults = 3)
        assertEquals(3, limited.hits.size)
        assertTrue(limited.truncated)

        val cancelled = FileSearch.search(SearchQuery(root, name = "f")) { false }
        assertTrue(cancelled.cancelled)
        assertTrue(cancelled.hits.isEmpty())
    }

    @Test
    fun symlinksAreNotFollowed() {
        val outside = tmp.newFolder("luar")
        File(outside, "rahasia.txt").writeText("x")
        try {
            java.nio.file.Files.createSymbolicLink(File(root, "tautan").toPath(), outside.toPath())
        } catch (e: UnsupportedOperationException) {
            return
        }
        assertEquals(emptyList<String>(), names(FileSearch.search(SearchQuery(root, name = "rahasia"))))
    }

    // ---------------- analisis penyimpanan ----------------

    @Test
    fun storageReportTotalsCategoriesAndRanking() {
        write("a.jpg", "x".repeat(100))
        write("dok/b.pdf", "x".repeat(300))
        write("dok/dalam/c.mp4", "x".repeat(600))
        write("lain.xyz", "x".repeat(10))

        val r = StorageAnalyzer.analyze(root, top = 2)

        assertEquals(1010L, r.totalBytes)
        assertEquals(4, r.files)
        assertEquals(2, r.folders)
        assertEquals(100L, r.byCategory[FileCategory.IMAGES])
        assertEquals(300L, r.byCategory[FileCategory.DOCUMENTS])
        assertEquals(600L, r.byCategory[FileCategory.VIDEO])
        assertEquals(10L, r.byCategory[FileCategory.OTHER])
        assertEquals(listOf(600L, 300L), r.largestFiles.map { it.bytes })
        assertEquals(listOf("dok", "a.jpg"), r.largestChildren.map { File(it.path).name })
        assertEquals(900L, r.largestChildren[0].bytes)
        assertFalse(r.cancelled)
    }

    @Test
    fun storageCancellationIsReported() {
        write("a.txt", "x")
        assertTrue(StorageAnalyzer.analyze(root) { false }.cancelled)
    }

    @Test
    fun storageCancellationIsCheckedBetweenEntriesInLargeFolder() {
        val large = File(root, "large").apply { mkdirs() }
        repeat(200) { index -> File(large, "file-$index.bin").writeText("x") }
        var checks = 0

        val report = StorageAnalyzer.analyze(root) {
            checks++
            checks <= 8
        }

        assertTrue(report.cancelled)
        assertTrue(report.files in 1..6)
        assertTrue(checks <= 9)
    }

    @Test
    fun storageAnalyzerHandlesNonDirectoryRoot() {
        val file = write("plain.txt", "content")

        val report = StorageAnalyzer.analyze(file)

        assertEquals(0L, report.totalBytes)
        assertEquals(0, report.files)
        assertFalse(report.cancelled)
    }

    // ---------------- duplikat ----------------

    @Test
    fun duplicatesAreGroupedByContentNotJustSize() {
        write("a.txt", "isi sama")
        write("sub/b.txt", "isi sama")
        write("c.txt", "isi lain!") // ukuran sama dengan "isi sama"+1? beda isi
        write("d.txt", "isi sam4") // ukuran sama (8) tetapi isi berbeda
        write("kosong1.txt", "")
        write("kosong2.txt", "")

        val report = DuplicateFinder.find(root)

        assertFalse(report.cancelled)
        val group = report.groups.single()
        assertEquals(listOf("a.txt", "b.txt"), group.files.map { it.name })
        assertEquals(8L, group.size)
        assertEquals(8L, group.reclaimableBytes)
    }

    @Test
    fun groupsAreSortedByReclaimableSpace() {
        write("k1.txt", "x".repeat(10)); write("k2.txt", "x".repeat(10))
        write("b1.txt", "y".repeat(100)); write("b2.txt", "y".repeat(100)); write("b3.txt", "y".repeat(100))

        val sizes = DuplicateFinder.find(root).groups.map { it.reclaimableBytes }

        assertEquals(listOf(200L, 10L), sizes)
    }

    @Test
    fun duplicateScanHonorsHiddenAndCancel() {
        write(".h/a.txt", "sama")
        write("b.txt", "sama")

        assertTrue(DuplicateFinder.find(root).groups.isEmpty())
        assertEquals(1, DuplicateFinder.find(root, includeHidden = true).groups.size)
        assertTrue(DuplicateFinder.find(root) { false }.cancelled)
    }

    @Test
    fun selectionNeverSelectsEveryCopy() {
        val a = write("a.txt", "sama")
        val b = write("b.txt", "sama")
        val c = write("c.txt", "sama")
        val groups = listOf(DuplicateGroup(4, "h", listOf(a, b, c)))

        val extras = DuplicateSelection.selectExtras(groups)
        assertEquals(setOf(b.absolutePath, c.absolutePath), extras)

        // mencoba memilih yang terakhir tersisa ditolak
        assertEquals(extras, DuplicateSelection.toggle(groups, extras, a.absolutePath))
        // membatalkan pilihan diizinkan
        assertEquals(setOf(c.absolutePath), DuplicateSelection.toggle(groups, extras, b.absolutePath))
        // memilih satu dari kosong diizinkan
        assertEquals(setOf(a.absolutePath), DuplicateSelection.toggle(groups, emptySet(), a.absolutePath))
        // path tak dikenal diabaikan
        assertEquals(emptySet<String>(), DuplicateSelection.toggle(groups, emptySet(), "/tidak/ada"))
    }

    @Test
    fun searchReportsUnreadableRootDirectory() {
        val unreadable = UnreadableDirectory(File(root, "unreadable"))

        val report = FileSearch.search(SearchQuery(unreadable, name = "target"))

        assertTrue(report.hits.isEmpty())
        assertEquals(1, report.inaccessibleDirectories)
        assertFalse(report.cancelled)
    }

    @Test
    fun storageAnalyzerReportsUnreadableRootDirectory() {
        val unreadable = UnreadableDirectory(File(root, "unreadable"))

        val report = StorageAnalyzer.analyze(unreadable)

        assertEquals(0L, report.totalBytes)
        assertEquals(1, report.inaccessibleDirectories)
        assertFalse(report.cancelled)
    }

    @Test
    fun duplicateFinderReportsUnreadableRootDirectory() {
        val unreadable = UnreadableDirectory(File(root, "unreadable"))

        val report = DuplicateFinder.find(unreadable)

        assertTrue(report.groups.isEmpty())
        assertEquals(1, report.inaccessibleDirectories)
        assertFalse(report.cancelled)
    }

    private class UnreadableDirectory(path: File) : File(path.absolutePath) {
        override fun isDirectory(): Boolean = true
        override fun listFiles(): Array<File>? = null
    }

}
