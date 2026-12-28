package id.shinlaunch.tools

import java.util.Base64
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class Base64CodecTest {
    @Test
    fun roundTripsUtf8Text() {
        val source = "ShinOS — Indonesia ✓"
        assertEquals(source, decodeBase64Utf8(encodeBase64Utf8(source)))
    }

    @Test
    fun acceptsWhitespaceBetweenBase64Lines() {
        val encoded = Base64.getEncoder().encodeToString("multi-line".toByteArray(Charsets.UTF_8))
        assertEquals("multi-line", decodeBase64Utf8(encoded.chunked(4).joinToString("\n")))
    }

    @Test
    fun rejectsInvalidBase64Characters() {
        assertThrows(IllegalArgumentException::class.java) {
            decodeBase64Utf8("%%%not-base64%%%")
        }
    }

    @Test
    fun rejectsDecodedBytesThatAreNotValidUtf8() {
        val invalidUtf8 = Base64.getEncoder().encodeToString(byteArrayOf(0xC3.toByte()))
        assertThrows(IllegalArgumentException::class.java) {
            decodeBase64Utf8(invalidUtf8)
        }
    }
}
