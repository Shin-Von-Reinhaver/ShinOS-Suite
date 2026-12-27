package id.shinlaunch.data

import java.io.File
import java.io.IOException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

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
}
