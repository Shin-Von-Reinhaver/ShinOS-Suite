package com.shinmanager.app.feature.files.domain

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class FileListerTest {

    @get:Rule
    val tmp = TemporaryFolder()

    private fun names(result: ListResult): List<String> =
        (result as ListResult.Success).entries.map { it.name }

    @Test
    fun foldersComeFirstThenFilesSortedByNameIgnoringCase() {
        val root = tmp.newFolder()
        File(root, "zeta").mkdir()
        File(root, "Alpha").mkdir()
        File(root, "b.txt").writeText("1")
        File(root, "A.txt").writeText("1")

        val result = FileLister.list(root, showHidden = false, sort = SortSpec())

        assertEquals(listOf("Alpha", "zeta", "A.txt", "b.txt"), names(result))
    }

    @Test
    fun hiddenFilesAreFilteredUnlessRequested() {
        val root = tmp.newFolder()
        File(root, ".rahasia").writeText("1")
        File(root, "biasa.txt").writeText("1")

        assertEquals(listOf("biasa.txt"), names(FileLister.list(root, false, SortSpec())))
        assertEquals(listOf(".rahasia", "biasa.txt"), names(FileLister.list(root, true, SortSpec())))
    }

    @Test
    fun sortBySizeAscendingAndDescending() {
        val root = tmp.newFolder()
        File(root, "kecil.txt").writeText("1")
        File(root, "besar.txt").writeText("1".repeat(100))
        File(root, "sedang.txt").writeText("1".repeat(10))

        val asc = FileLister.list(root, false, SortSpec(SortField.SIZE, ascending = true))
        val desc = FileLister.list(root, false, SortSpec(SortField.SIZE, ascending = false))

        assertEquals(listOf("kecil.txt", "sedang.txt", "besar.txt"), names(asc))
        assertEquals(listOf("besar.txt", "sedang.txt", "kecil.txt"), names(desc))
    }

    @Test
    fun descendingSortKeepsFoldersOnTop() {
        val root = tmp.newFolder()
        File(root, "a").mkdir()
        File(root, "z.txt").writeText("1")

        val desc = FileLister.list(root, false, SortSpec(SortField.NAME, ascending = false))

        assertEquals(listOf("a", "z.txt"), names(desc))
    }

    @Test
    fun sortByTypeGroupsByExtension() {
        val root = tmp.newFolder()
        File(root, "b.txt").writeText("1")
        File(root, "a.png").writeText("1")
        File(root, "c.png").writeText("1")

        val result = FileLister.list(root, false, SortSpec(SortField.TYPE))

        assertEquals(listOf("a.png", "c.png", "b.txt"), names(result))
    }

    @Test
    fun missingAndNonDirectoryAreReportedAsFailures() {
        val root = tmp.newFolder()
        val file = File(root, "f.txt").also { it.writeText("1") }

        val missing = FileLister.list(File(root, "tidak-ada"), false, SortSpec())
        val notDir = FileLister.list(file, false, SortSpec())

        assertEquals(ListResult.Failure(ListFailure.NOT_FOUND), missing)
        assertEquals(ListResult.Failure(ListFailure.NOT_A_DIRECTORY), notDir)
        assertTrue(FileLister.list(root, false, SortSpec()) is ListResult.Success)
    }
}
