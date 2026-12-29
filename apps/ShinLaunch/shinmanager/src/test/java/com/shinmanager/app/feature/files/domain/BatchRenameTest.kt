package com.shinmanager.app.feature.files.domain

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class BatchRenameTest {

    @get:Rule
    val tmp = TemporaryFolder()

    private lateinit var dir: File

    @Before
    fun setUp() {
        dir = tmp.newFolder("d")
    }

    private fun file(name: String, text: String = "x"): File = File(dir, name).also { it.writeText(text) }

    private fun newNames(files: List<File>, spec: RenameSpec) = BatchRename.plan(files, spec).map { it.newName }

    @Test
    fun prefixSuffixAndExtension() {
        val f = file("foto.JPG")
        assertEquals(
            listOf("2024_foto_v2.jpg"),
            newNames(listOf(f), RenameSpec(prefix = "2024_", suffix = "_v2", newExtension = ".jpg")),
        )
    }

    @Test
    fun literalAndRegexReplace() {
        val a = file("a b c.txt")
        assertEquals(listOf("a_b_c.txt"), newNames(listOf(a), RenameSpec(find = " ", replace = "_")))

        val img = file("img123.png")
        assertEquals(
            listOf("photo-123.png"),
            newNames(listOf(img), RenameSpec(find = "img(\\d+)", replace = "photo-$1", regex = true)),
        )
    }

    @Test
    fun caseInsensitiveLiteralReplace() {
        val f = file("Laporan LAPORAN.txt")
        assertEquals(
            listOf("x x.txt"),
            newNames(listOf(f), RenameSpec(find = "laporan", replace = "x", caseSensitive = false)),
        )
    }

    @Test
    fun counterAtStartAndEndFollowsSelectionOrder() {
        val a = file("a.txt")
        val b = file("b.txt")
        assertEquals(
            listOf("001_a.txt", "002_b.txt"),
            newNames(listOf(a, b), RenameSpec(counterStart = 1, counterDigits = 3)),
        )
        assertEquals(
            listOf("a_10.txt", "b_11.txt"),
            newNames(listOf(a, b), RenameSpec(counterStart = 10, counterAtEnd = true)),
        )
    }

    @Test
    fun counterDoesNotOverflowAtIntMaximum() {
        val a = file("a.txt")
        val b = file("b.txt")
        assertEquals(
            listOf("2147483647_a.txt", "2147483648_b.txt"),
            newNames(listOf(a, b), RenameSpec(counterStart = Int.MAX_VALUE)),
        )
    }

    @Test
    fun caseModeAppliesToBaseOnly() {
        val f = file("ABC.TXT")
        assertEquals(listOf("abc.TXT"), newNames(listOf(f), RenameSpec(caseMode = CaseMode.LOWER)))
    }

    @Test
    fun foldersHaveNoExtensionAndDotfilesAreWhole() {
        val folder = File(dir, "proyek.v2").also { it.mkdir() }
        val dot = file(".bashrc")
        assertEquals(listOf("baru_proyek.v2"), newNames(listOf(folder), RenameSpec(prefix = "baru_")))
        assertEquals(listOf("x.bashrc"), newNames(listOf(dot), RenameSpec(prefix = "x")))
    }

    @Test
    fun unchangedItemsHaveNoProblem() {
        val plan = BatchRename.plan(listOf(file("a.txt")), RenameSpec())
        assertFalse(plan.single().changed)
        assertNull(plan.single().problem)
    }

    @Test
    fun invalidNamesAndRegexAreFlagged() {
        val f = file("a.txt")
        assertEquals(
            RenameProblem.INVALID_NAME,
            BatchRename.plan(listOf(f), RenameSpec(find = "a", replace = "x/y")).single().problem,
        )
        assertEquals(
            RenameProblem.INVALID_REGEX,
            BatchRename.plan(listOf(f), RenameSpec(find = "([", regex = true)).single().problem,
        )
    }

    @Test
    fun collisionsBetweenSelectedFilesAreFlagged() {
        val a = file("ax.txt")
        val b = file("a.txt")
        val plan = BatchRename.plan(listOf(a, b), RenameSpec(find = "x", replace = ""))
        assertEquals(RenameProblem.DUPLICATE_TARGET, plan[0].problem)
        assertNull(plan[1].problem) // a.txt tidak berubah

        val c = file("p1.txt")
        val d = file("p2.txt")
        val both = BatchRename.plan(listOf(c, d), RenameSpec(find = "\\d", replace = "", regex = true))
        assertTrue(both.all { it.problem == RenameProblem.DUPLICATE_TARGET })
    }

    @Test
    fun existingUnselectedFileBlocksTarget() {
        val a = file("a.txt")
        file("b.txt")
        val plan = BatchRename.plan(listOf(a), RenameSpec(find = "a", replace = "b"))
        assertEquals(RenameProblem.EXISTS_ON_DISK, plan.single().problem)
    }

    @Test
    fun applyRenamesAndUndoRestores() {
        val a = file("a.txt", "A")
        val b = file("b.txt", "B")
        val plan = BatchRename.plan(listOf(a, b), RenameSpec(prefix = "x_"))

        val result = BatchRename.apply(plan)

        assertTrue(result.failures.isEmpty())
        assertEquals("A", File(dir, "x_a.txt").readText())
        assertEquals("B", File(dir, "x_b.txt").readText())
        assertFalse(a.exists())
        assertEquals(emptyList<String>(), dir.list()!!.filter { it.startsWith(".shinrename") })

        val undone = BatchRename.undo(result.applied)
        assertTrue(undone.failures.isEmpty())
        assertEquals("A", File(dir, "a.txt").readText())
        assertEquals("B", File(dir, "b.txt").readText())
    }

    @Test
    fun swappingNamesWorksThanksToTwoPhases() {
        val a = file("a.txt", "A")
        val b = file("b.txt", "B")
        val plan = listOf(
            RenamePlanItem(a, "a.txt", "b.txt", null),
            RenamePlanItem(b, "b.txt", "a.txt", null),
        )

        val result = BatchRename.apply(plan)

        assertTrue(result.failures.isEmpty())
        assertEquals("A", File(dir, "b.txt").readText())
        assertEquals("B", File(dir, "a.txt").readText())
    }

    @Test
    fun midwayFailureRollsEverythingBack() {
        val a = file("a.txt", "A")
        val b = file("b.txt", "B")
        val plan = BatchRename.plan(listOf(a, b), RenameSpec(prefix = "x_"))
        file("x_b.txt", "penghalang") // muncul setelah rencana dibuat

        val result = BatchRename.apply(plan)

        assertTrue(result.applied.isEmpty())
        assertEquals(1, result.failures.size)
        assertEquals("A", File(dir, "a.txt").readText())
        assertEquals("B", File(dir, "b.txt").readText())
        assertEquals("penghalang", File(dir, "x_b.txt").readText())
        assertFalse(File(dir, "x_a.txt").exists())
        assertEquals(emptyList<String>(), dir.list()!!.filter { it.startsWith(".shinrename") })
    }

    @Test
    fun folderCompareReportsCancellationDuringContentRead() {
        val left = tmp.newFolder("left")
        val right = tmp.newFolder("right")
        File(left, "same.bin").writeBytes(ByteArray(128 * 1024) { 1 })
        File(right, "same.bin").writeBytes(ByteArray(128 * 1024) { 1 })
        var checks = 0

        val report = FolderCompare.compare(left, right, contentCompare = true) {
            checks++
            checks < 4
        }

        assertTrue(report.cancelled)
        assertTrue(report.entries.isEmpty())
    }

    @Test
    fun applyRefusesPlansWithProblems() {
        val a = file("a.txt")
        file("b.txt")
        val plan = BatchRename.plan(listOf(a), RenameSpec(find = "a", replace = "b"))

        val result = BatchRename.apply(plan)

        assertTrue(result.applied.isEmpty())
        assertTrue(a.exists())
    }
}
