package com.shinmanager.app.feature.files.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class OrganizerTest {
    @get:Rule
    val tmp = TemporaryFolder()

    @Test
    fun movesByCategoryWithoutOverwritingAndUndoRestores() {
        val dir = tmp.root
        File(dir, "a.jpg").writeText("baru")
        File(dir, "b.pdf").writeText("pdf")
        File(dir, ".hidden.jpg").writeText("x")
        File(dir, "c.unknownext").writeText("y")
        File(dir, "Gambar").mkdir()
        File(dir, "Gambar/a.jpg").writeText("lama")

        val plan = Organizer.plan(dir)
        assertEquals(listOf(FileCategory.IMAGES, FileCategory.DOCUMENTS), plan.map { it.category })

        val result = Organizer.apply(dir, plan) { if (it == FileCategory.IMAGES) "Gambar" else "Dokumen" }
        assertEquals(2, result.moves.size)
        assertEquals("lama", File(dir, "Gambar/a.jpg").readText())
        assertTrue(File(dir, ".hidden.jpg").exists())
        assertTrue(File(dir, "c.unknownext").exists())

        assertEquals(0, Organizer.undo(result))
        assertEquals("baru", File(dir, "a.jpg").readText())
        assertTrue(File(dir, "b.pdf").exists())
        assertFalse(File(dir, "Dokumen").exists())
        assertTrue(File(dir, "Gambar/a.jpg").exists())
    }
}
