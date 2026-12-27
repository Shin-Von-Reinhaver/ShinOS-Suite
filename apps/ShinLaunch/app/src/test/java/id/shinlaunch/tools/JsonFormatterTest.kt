package id.shinlaunch.tools

import kotlinx.serialization.SerializationException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class JsonFormatterTest {
    @Test
    fun formatsObjectAndArrayDocuments() {
        assertEquals(
            "{\n  \"name\": \"ShinOS\",\n  \"ready\": true\n}",
            formatJsonDocument("{\"name\":\"ShinOS\",\"ready\":true}"),
        )
        assertEquals("[\n  1,\n  2\n]", formatJsonDocument("[1,2]"))
    }

    @Test
    fun acceptsPrimitiveJsonRoots() {
        assertEquals("\"ShinOS\"", formatJsonDocument("\"ShinOS\""))
        assertEquals("42", formatJsonDocument("42"))
        assertEquals("true", formatJsonDocument("true"))
        assertEquals("null", formatJsonDocument("null"))
    }

    @Test
    fun rejectsTrailingNonJsonContent() {
        assertThrows(SerializationException::class.java) {
            formatJsonDocument("{\"valid\":true} trailing")
        }
    }
}
