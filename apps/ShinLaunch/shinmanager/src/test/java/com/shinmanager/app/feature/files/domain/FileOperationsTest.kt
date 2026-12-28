package com.shinmanager.app.feature.files.domain

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class FileOperationsTest {

    @get:Rule
    val tmp = TemporaryFolder()

    private fun file(dir: File, name: String, text: String = "isi"): File =
        File(dir, name).also { it.writeText(text) }

    // ---- validateName ----

    @Test
    fun validateNameTrimsAndRejectsBadNames() {
        assertEquals("a.txt", FileOperations.validateName("  a.txt "))
        assertNull(FileOperations.validateName(""))
        assertNull(FileOperations.validateName("   "))
        assertNull(FileOperations.validateName("."))
        assertNull(FileOperations.validateName(".."))
        assertNull(FileOperations.validateName("a/b"))
        assertNull(FileOperations.validateName("a\u0000b"))
        assertNull(FileOperations.validateName("x".repeat(256)))
        assertEquals("x".repeat(255), FileOperations.validateName("x".repeat(255)))
    }

    // ---- createFolder ----

    @Test
    fun createFolderSucceedsAndRefusesDuplicates() {
        val root = tmp.newFolder()
        val ok = FileOperations.createFolder(root, "Baru")
        assertTrue(ok is OpResult.Ok)
        assertTrue(File(root, "Baru").isDirectory)

        val again = FileOperations.createFolder(root, "Baru")
        assertEquals(OpResult.Failed(FailureReason.ALREADY_EXISTS), again)
        assertEquals(OpResult.Failed(FailureReason.INVALID_NAME), FileOperations.createFolder(root, "a/b"))
    }

    // ---- rename ----

    @Test
    fun renameMovesFileAndRefusesExistingTarget() {
        val root = tmp.newFolder()
        val a = file(root, "a.txt")
        file(root, "b.txt")

        assertEquals(OpResult.Failed(FailureReason.ALREADY_EXISTS), FileOperations.rename(a, "b.txt"))
        assertTrue(a.exists())

        val result = FileOperations.rename(a, "c.txt")
        assertTrue(result is OpResult.Ok)
        assertFalse(a.exists())
        assertEquals("isi", File(root, "c.txt").readText())
    }

    // ---- uniqueTarget ----

    @Test
    fun uniqueTargetNumbersBeforeExtensionAndKeepsFoldersWhole() {
        val root = tmp.newFolder()
        file(root, "a.txt")
        file(root, "a (1).txt")
        File(root, "dir.v2").mkdir()
        file(root, ".bashrc")

        assertEquals("a (2).txt", FileOperations.uniqueTarget(root, "a.txt", false)?.name)
        assertEquals("dir.v2 (1)", FileOperations.uniqueTarget(root, "dir.v2", true)?.name)
        assertEquals(".bashrc (1)", FileOperations.uniqueTarget(root, ".bashrc", false)?.name)
        assertEquals("baru.txt", FileOperations.uniqueTarget(root, "baru.txt", false)?.name)
    }

    // ---- copy ----

    @Test
    fun copyFileKeepsOriginalAndContent() {
        val src = tmp.newFolder()
        val dst = tmp.newFolder()
        val f = file(src, "a.txt", "halo")

        val report = FileOperations.copy(listOf(f), dst, ConflictPolicy.KEEP_BOTH)

        assertEquals(1, report.succeeded)
        assertEquals(0, report.failed)
        assertEquals("halo", File(dst, "a.txt").readText())
        assertTrue(f.exists())
        assertEquals(emptyList<String>(), dst.list()!!.filter { it.endsWith(".shinpart") })
    }

    @Test
    fun copyDoesNotOverwriteAnExistingTemporaryFile() {
        val src = tmp.newFolder()
        val dst = tmp.newFolder()
        val source = file(src, "a.txt", "new content")
        val reservedTemp = file(dst, ".a.txt.shinpart", "keep this temporary data")

        val report = FileOperations.copy(listOf(source), dst, ConflictPolicy.KEEP_BOTH)

        assertEquals(1, report.succeeded)
        assertEquals("new content", File(dst, "a.txt").readText())
        assertEquals("keep this temporary data", reservedTemp.readText())
        assertTrue(source.exists())
    }

    @Test
    fun copyKeepBothNeverOverwrites() {
        val src = tmp.newFolder()
        val dst = tmp.newFolder()
        val f = file(src, "a.txt", "baru")
        file(dst, "a.txt", "lama")

        val report = FileOperations.copy(listOf(f), dst, ConflictPolicy.KEEP_BOTH)

        assertEquals(1, report.succeeded)
        assertEquals("lama", File(dst, "a.txt").readText())
        assertEquals("baru", File(dst, "a (1).txt").readText())
    }

    @Test
    fun copySkipLeavesExistingUntouched() {
        val src = tmp.newFolder()
        val dst = tmp.newFolder()
        val f = file(src, "a.txt", "baru")
        file(dst, "a.txt", "lama")

        val report = FileOperations.copy(listOf(f), dst, ConflictPolicy.SKIP)

        assertEquals(0, report.succeeded)
        assertEquals(1, report.skipped)
        assertEquals("lama", File(dst, "a.txt").readText())
    }

    @Test
    fun copyDirectoryIsRecursive() {
        val src = tmp.newFolder()
        val dst = tmp.newFolder()
        val dir = File(src, "proyek").also { it.mkdir() }
        file(dir, "x.txt", "1")
        File(dir, "sub").mkdir()
        file(File(dir, "sub"), "y.txt", "2")

        val report = FileOperations.copy(listOf(dir), dst, ConflictPolicy.KEEP_BOTH)

        assertEquals(1, report.succeeded)
        assertEquals("1", File(dst, "proyek/x.txt").readText())
        assertEquals("2", File(dst, "proyek/sub/y.txt").readText())
        assertTrue(File(src, "proyek/x.txt").exists())
    }

    @Test
    fun failedNestedCopyRemovesThePartialDestinationTree() {
        val src = tmp.newFolder()
        val dst = tmp.newFolder()
        val folder = File(src, "project").also { it.mkdir() }
        file(folder, "copied-first.txt", "must not remain")
        val outside = file(src, "outside.txt", "outside")
        val link = File(folder, "blocked-link")
        try {
            java.nio.file.Files.createSymbolicLink(link.toPath(), outside.toPath())
        } catch (_: UnsupportedOperationException) {
            return
        } catch (_: java.io.IOException) {
            return
        } catch (_: SecurityException) {
            return
        }

        val report = FileOperations.copy(listOf(folder), dst, ConflictPolicy.KEEP_BOTH)

        assertEquals(FailureReason.SYMLINK_UNSUPPORTED, report.failures.single().reason)
        assertFalse(File(dst, "project").exists())
        assertTrue(File(folder, "copied-first.txt").exists())
        assertEquals("must not remain", File(folder, "copied-first.txt").readText())
    }

    @Test
    fun copyDirectoryIntoItselfOrDescendantIsRefused() {
        val root = tmp.newFolder()
        val dir = File(root, "a").also { it.mkdir() }
        val child = File(dir, "b").also { it.mkdir() }

        val intoSelf = FileOperations.copy(listOf(dir), dir, ConflictPolicy.KEEP_BOTH)
        val intoChild = FileOperations.copy(listOf(dir), child, ConflictPolicy.KEEP_BOTH)

        assertEquals(FailureReason.INTO_ITSELF, intoSelf.failures.single().reason)
        assertEquals(FailureReason.INTO_ITSELF, intoChild.failures.single().reason)
        assertEquals(listOf("b"), dir.list()!!.toList())
    }

    @Test
    fun copyRejectsExcessiveDirectoryDepthAndCleansPartialOutput() {
        val sourceRoot = tmp.newFolder()
        val destination = tmp.newFolder()
        var deepest = File(sourceRoot, "root").also { assertTrue(it.mkdir()) }
        repeat(129) { index ->
            deepest = File(deepest, "d$index").also { assertTrue(it.mkdir()) }
        }

        val report = FileOperations.copy(listOf(File(sourceRoot, "root")), destination, ConflictPolicy.KEEP_BOTH)

        assertEquals(FailureReason.TOO_DEEP, report.failures.single().reason)
        assertFalse(File(destination, "root").exists())
        assertTrue(File(sourceRoot, "root").isDirectory)
    }

    @Test
    fun deletePreflightsDepthAndLeavesOverLimitTreeUntouched() {
        val root = tmp.newFolder()
        var deepest = File(root, "root").also { assertTrue(it.mkdir()) }
        repeat(129) { index ->
            deepest = File(deepest, "d$index").also { assertTrue(it.mkdir()) }
        }

        val report = FileOperations.delete(listOf(File(root, "root")))

        assertEquals(1, report.failed)
        assertTrue(File(root, "root").isDirectory)
        assertTrue(deepest.isDirectory)
    }

    @Test
    fun copyMissingSourceIsReportedNotThrown() {
        val dst = tmp.newFolder()
        val report = FileOperations.copy(listOf(File(dst, "tidak-ada")), dst, ConflictPolicy.SKIP)
        assertEquals(FailureReason.NOT_FOUND, report.failures.single().reason)
    }

    // ---- move ----

    @Test
    fun moveRelocatesFile() {
        val src = tmp.newFolder()
        val dst = tmp.newFolder()
        val f = file(src, "a.txt", "pindah")

        val report = FileOperations.move(listOf(f), dst, ConflictPolicy.KEEP_BOTH)

        assertEquals(1, report.succeeded)
        assertFalse(f.exists())
        assertEquals("pindah", File(dst, "a.txt").readText())
    }

    @Test
    fun moveToSameFolderIsSkipped() {
        val root = tmp.newFolder()
        val f = file(root, "a.txt")

        val report = FileOperations.move(listOf(f), root, ConflictPolicy.KEEP_BOTH)

        assertEquals(1, report.skipped)
        assertTrue(f.exists())
        assertEquals(listOf("a.txt"), root.list()!!.toList())
    }

    @Test
    fun moveWithConflictSkipKeepsSource() {
        val src = tmp.newFolder()
        val dst = tmp.newFolder()
        val f = file(src, "a.txt", "baru")
        file(dst, "a.txt", "lama")

        val report = FileOperations.move(listOf(f), dst, ConflictPolicy.SKIP)

        assertEquals(1, report.skipped)
        assertTrue(f.exists())
        assertEquals("lama", File(dst, "a.txt").readText())
    }

    // ---- delete ----

    @Test
    fun deleteRemovesFilesAndFoldersRecursively() {
        val root = tmp.newFolder()
        val f = file(root, "a.txt")
        val dir = File(root, "d").also { it.mkdir() }
        file(dir, "x.txt")
        File(dir, "sub").mkdir()

        val report = FileOperations.delete(listOf(f, dir))

        assertEquals(2, report.succeeded)
        assertEquals(0, report.failed)
        assertEquals(0, root.list()!!.size)
    }

    @Test
    fun deleteReportsMissingFile() {
        val root = tmp.newFolder()
        val report = FileOperations.delete(listOf(File(root, "gaib")))
        assertEquals(FailureReason.NOT_FOUND, report.failures.single().reason)
    }

    @Test
    fun symlinksAreNeverFollowedOrCopied() {
        val root = tmp.newFolder()
        val dst = tmp.newFolder()
        val target = file(root, "asli.txt", "x")
        val link = File(root, "tautan")
        try {
            java.nio.file.Files.createSymbolicLink(link.toPath(), target.toPath())
        } catch (e: UnsupportedOperationException) {
            return // filesystem tidak mendukung symlink: tes dilewati
        }

        val report = FileOperations.copy(listOf(link), dst, ConflictPolicy.KEEP_BOTH)
        assertEquals(FailureReason.SYMLINK_UNSUPPORTED, report.failures.single().reason)
        assertEquals(0, dst.list()!!.size)

        // hapus symlink tidak boleh menghapus target-nya
        FileOperations.delete(listOf(link))
        assertTrue(target.exists())
        assertNotNull(target.readText())
    }
}
