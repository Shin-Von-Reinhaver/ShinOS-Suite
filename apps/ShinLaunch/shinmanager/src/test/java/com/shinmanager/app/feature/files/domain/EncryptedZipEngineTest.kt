package com.shinmanager.app.feature.files.domain

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class EncryptedZipEngineTest {
    @get:Rule
    val tmp = TemporaryFolder()

    @Test
    fun aesZipRoundTripRestoresFilesWithCorrectPassword() {
        val source = tmp.newFolder("source")
        File(source, "secret.txt").writeText("offline encrypted backup")
        val archive = File(tmp.root, "secure.zip")
        val destination = File(tmp.root, "restored").apply { mkdir() }

        val created = EncryptedZipEngine.create(listOf(source), archive, "correct horse battery".toCharArray())
        val extracted = EncryptedZipEngine.extract(archive, destination, "correct horse battery".toCharArray())

        assertEquals(null, created.aborted)
        assertEquals(null, extracted.aborted)
        assertEquals("offline encrypted backup", File(destination, "source/secret.txt").readText())
    }

    @Test
    fun wrongPasswordFailsAndLeavesDestinationEmpty() {
        val source = tmp.newFolder("source")
        File(source, "secret.txt").writeText("secret")
        val archive = File(tmp.root, "secure.zip")
        EncryptedZipEngine.create(listOf(source), archive, "correct horse battery".toCharArray())
        val destination = File(tmp.root, "restored").apply { mkdir() }

        val result = EncryptedZipEngine.extract(archive, destination, "wrong password".toCharArray())

        assertEquals(ArchiveProblem.ENCRYPTED, result.aborted)
        assertTrue(destination.listFiles().isNullOrEmpty())
    }
    @Test
    fun refusesToCreateArchiveInsideSourceDirectory() {
        val source = tmp.newFolder("source")
        File(source, "payload.txt").writeText("content")
        val nested = File(source, "nested").apply { mkdir() }
        val archive = File(nested, "backup.zip")

        val result = EncryptedZipEngine.create(listOf(source), archive, "correct horse battery".toCharArray())

        assertEquals(ArchiveProblem.UNSAFE_PATH, result.aborted)
        assertTrue(nested.listFiles().isNullOrEmpty())
    }

}
