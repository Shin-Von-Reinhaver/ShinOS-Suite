package com.shinmanager.app.feature.files.domain

import java.io.File
import java.util.Properties
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class TrashStoreTest {

    @get:Rule
    val tmp = TemporaryFolder()

    private lateinit var trashRoot: File
    private lateinit var work: File
    private var now = 1_000L
    private var counter = 0
    private lateinit var store: TrashStore

    @Before
    fun setUp() {
        trashRoot = tmp.newFolder("trash")
        work = tmp.newFolder("work")
        store = TrashStore(trashRoot, clock = { now++ }, newId = { "id${counter++}" })
    }

    private fun file(name: String, text: String = "isi", dir: File = work): File =
        File(dir, name).also { it.writeText(text) }

    @Test
    fun trashedFileDisappearsAndIsListedWithOrigin() {
        val f = file("a.txt")

        val result = store.moveToTrash(listOf(f))

        assertEquals(1, result.trashed.size)
        assertFalse(f.exists())
        val item = store.list().single()
        assertEquals("a.txt", item.name)
        assertEquals(f.absolutePath, item.originalPath)
        assertFalse(item.isDirectory)
        assertEquals(3L, item.sizeBytes)
    }

    @Test
    fun restoreBringsFileBackWithContent() {
        val f = file("a.txt", "rahasia")
        val id = store.moveToTrash(listOf(f)).trashed.single().id

        val report = store.restore(listOf(id))

        assertEquals(1, report.succeeded)
        assertEquals("rahasia", f.readText())
        assertTrue(store.list().isEmpty())
        assertFalse(File(trashRoot, id).exists())
    }

    @Test
    fun restoreNeverOverwritesExistingFile() {
        val f = file("a.txt", "lama")
        val id = store.moveToTrash(listOf(f)).trashed.single().id
        file("a.txt", "baru") // nama asli dipakai file lain setelah dihapus

        store.restore(listOf(id))

        assertEquals("baru", File(work, "a.txt").readText())
        assertEquals("lama", File(work, "a (1).txt").readText())
    }

    @Test
    fun restoreRecreatesMissingParentFolder() {
        val sub = File(work, "sub").also { it.mkdir() }
        val f = file("x.txt", "1", sub)
        val id = store.moveToTrash(listOf(f)).trashed.single().id
        sub.deleteRecursively()

        val report = store.restore(listOf(id))

        assertEquals(1, report.succeeded)
        assertEquals("1", File(work, "sub/x.txt").readText())
    }

    @Test
    fun folderRoundTripKeepsTree() {
        val dir = File(work, "proyek").also { it.mkdir() }
        file("a.txt", "1", dir)
        File(dir, "sub").mkdir()
        file("b.txt", "22", File(dir, "sub"))

        val item = store.moveToTrash(listOf(dir)).trashed.single()
        assertTrue(item.isDirectory)
        assertEquals(3L, item.sizeBytes)
        assertFalse(dir.exists())

        store.restore(listOf(item.id))

        assertEquals("1", File(dir, "a.txt").readText())
        assertEquals("22", File(dir, "sub/b.txt").readText())
    }

    @Test
    fun listIsNewestFirst() {
        val a = file("a.txt")
        val b = file("b.txt")
        store.moveToTrash(listOf(a))
        store.moveToTrash(listOf(b))

        assertEquals(listOf("b.txt", "a.txt"), store.list().map { it.name })
    }

    @Test
    fun purgeAndEmptyRemoveForever() {
        val a = file("a.txt")
        val b = file("b.txt")
        val ids = store.moveToTrash(listOf(a, b)).trashed.map { it.id }

        assertEquals(1, store.purge(listOf(ids[0])).succeeded)
        assertEquals(1, store.list().size)

        store.empty()
        assertTrue(store.list().isEmpty())
        assertEquals(0, trashRoot.list()!!.size)
    }

    @Test
    fun missingSourceIsReportedNotThrown() {
        val result = store.moveToTrash(listOf(File(work, "gaib")))
        assertEquals(FailureReason.NOT_FOUND, result.failures.single().reason)
        assertTrue(result.trashed.isEmpty())
    }

    @Test
    fun corruptOrOrphanItemsAreIgnoredByListButClearedByEmpty() {
        File(trashRoot, "yatim").mkdir()
        File(trashRoot, "yatim/data.txt").writeText("x")

        assertTrue(store.list().isEmpty())
        store.empty()
        assertEquals(0, trashRoot.list()!!.size)
    }

    @Test
    fun pathTraversalIdsAreRejected() {
        val outside = file("penting.txt")
        val report = store.purge(listOf("../work"))
        assertEquals(1, report.failed)
        assertTrue(outside.exists())
        assertEquals(1, store.restore(listOf("../work")).failed)
    }


    @Test
    fun metadataCannotRestoreAFileOutsideItsTrashEntry() {
        val outside = file("outside.txt", "keep", trashRoot)
        val itemDir = File(trashRoot, "crafted").also { it.mkdirs() }
        val metadata = Properties().apply {
            setProperty("name", "../outside.txt")
            setProperty("originalPath", File(work, "restored.txt").absolutePath)
            setProperty("deletedAt", "1000")
            setProperty("isDirectory", "false")
            setProperty("sizeBytes", "4")
        }
        File(itemDir, "meta.properties").writer(Charsets.UTF_8).use { metadata.store(it, null) }

        val report = store.restore(listOf("crafted"))

        assertEquals(1, report.failed)
        assertTrue(outside.exists())
        assertEquals("keep", outside.readText())
        assertTrue(store.list().isEmpty())
    }

    @Test
    fun folderCannotBeTrashedIntoItself() {
        val inner = File(work, "inner").also { it.mkdir() }
        val nested = TrashStore(File(inner, ".trash"), newId = { "n1" })

        val result = nested.moveToTrash(listOf(work))

        assertEquals(FailureReason.INTO_ITSELF, result.failures.single().reason)
        assertTrue(inner.exists())
    }

    @Test
    fun bookmarkCodecRoundTripsAndFilters() {
        val encoded = BookmarkCodec.encode(listOf("/a", "/b", "/a", "", "/bad\npath"))
        assertEquals(listOf("/a", "/b"), BookmarkCodec.decode(encoded))
        assertEquals(emptyList<String>(), BookmarkCodec.decode(null))
        assertEquals(listOf("/a", "/b"), BookmarkCodec.add(listOf("/a"), "/b"))
        assertEquals(listOf("/a"), BookmarkCodec.add(listOf("/a"), "/a"))
        assertEquals(listOf("/a"), BookmarkCodec.add(listOf("/a"), "/x\ny"))
        assertEquals(listOf("/b"), BookmarkCodec.remove(listOf("/a", "/b"), "/a"))
    }
}
