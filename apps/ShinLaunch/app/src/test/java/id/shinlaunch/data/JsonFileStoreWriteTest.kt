package id.shinlaunch.data

import java.io.File
import java.io.IOException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.builtins.serializer

class JsonFileStoreWriteTest {
    @get:Rule
    val temporaryFolder = TemporaryFolder()

    @Test
    fun replacementUpdatesExistingFile() {
        val destination = File(temporaryFolder.root, "settings.json").apply { writeText("old") }
        val temporary = File(temporaryFolder.root, "settings.json.tmp").apply { writeText("new") }

        replaceFilePreservingOriginal(temporary, destination)

        assertEquals("new", destination.readText())
        assertEquals(false, temporary.exists())
    }

    @Test
    fun failedReplacementKeepsPreviousFile() {
        val destination = File(temporaryFolder.root, "settings.json").apply { writeText("stable") }
        val missingTemporary = File(temporaryFolder.root, "missing.tmp")

        assertThrows(IOException::class.java) {
            replaceFilePreservingOriginal(missingTemporary, destination)
        }

        assertEquals("stable", destination.readText())
    }

    @Test
    fun writeDoesNotOverwriteAnotherWritersTemporaryFile() {
        val destination = File(temporaryFolder.root, "settings.json")
        val reservedTemporary = File(temporaryFolder.root, "settings.json.tmp")
            .apply { writeText("another writer's data") }
        val store = JsonFileStore(destination, String.serializer()) { "default" }

        runBlocking { store.write("updated") }

        assertEquals("\\"updated\\"", destination.readText())
        assertEquals("another writer's data", reservedTemporary.readText())
    }

    @Test
    fun readDoesNotQuarantineFileWhenDiskReadFails() {
        val unreadable = File(temporaryFolder.root, "settings.json").apply { mkdir() }
        val store = JsonFileStore(unreadable, String.serializer()) { "default" }

        assertThrows(IOException::class.java) {
            runBlocking { store.read() }
        }

        assertTrue(unreadable.isDirectory)
        assertFalse(File(temporaryFolder.root, "settings.json.corrupt").exists())
    }


    @Test
    fun corruptQuarantineUsesUniqueBackupWithoutOverwritingExistingBackup() {
        val destination = File(temporaryFolder.root, "settings.json").apply { writeText("{") }
        val existingBackup = File(temporaryFolder.root, "settings.json.corrupt").apply { writeText("previous") }

        quarantineCorruptFile(destination)

        assertFalse(destination.exists())
        assertEquals("previous", existingBackup.readText())
        val generated = temporaryFolder.root.listFiles()
            .orEmpty()
            .filter { it.name.startsWith("settings.json.corrupt.") }
        assertEquals(1, generated.size)
        assertEquals("{", generated.single().readText())
    }

    @Test
    fun malformedJsonIsQuarantinedAndReturnsDefault() {
        val destination = File(temporaryFolder.root, "settings.json").apply { writeText("{") }
        val store = JsonFileStore(destination, String.serializer()) { "fallback" }

        assertEquals("fallback", runBlocking { store.read() })
        assertFalse(destination.exists())
        assertTrue(
            temporaryFolder.root.listFiles().orEmpty().any {
                it.name.startsWith("settings.json.corrupt.") && it.readText() == "{"
            },
        )
    }
}
