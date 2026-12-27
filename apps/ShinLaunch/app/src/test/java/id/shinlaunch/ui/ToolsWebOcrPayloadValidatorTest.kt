package id.shinlaunch.ui

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertNotNull
import org.junit.Test

class ToolsWebOcrPayloadValidatorTest {
    private val token = "screen-token"

    @Test
    fun acceptsBoundedBase64ImagePayload() {
        val bytes = byteArrayOf(1, 2, 3)
        val encoded = java.util.Base64.getEncoder().encodeToString(bytes)

        val result = ToolsWebOcrPayloadValidator.parse(
            requestToken = token,
            expectedToken = token,
            requestId = "req_123",
            dataUrl = "data:image/png;base64,$encoded",
        )

        assertNotNull(result)
        assertArrayEquals(bytes, result!!)
    }

    @Test
    fun rejectsMismatchedToken() {
        assertNull(
            ToolsWebOcrPayloadValidator.parse(
                requestToken = "wrong",
                expectedToken = token,
                requestId = "req_123",
                dataUrl = "data:image/png;base64,AQID",
            ),
        )
    }

    @Test
    fun rejectsInvalidRequestIdentifier() {
        assertNull(
            ToolsWebOcrPayloadValidator.parse(
                requestToken = token,
                expectedToken = token,
                requestId = "../bad",
                dataUrl = "data:image/png;base64,AQID",
            ),
        )
    }

    @Test
    fun rejectsNonImageDataUrl() {
        assertNull(
            ToolsWebOcrPayloadValidator.parse(
                requestToken = token,
                expectedToken = token,
                requestId = "req_123",
                dataUrl = "data:text/html;base64,PGgxPk5vPC9oMT4=",
            ),
        )
    }

    @Test
    fun rejectsMalformedBase64() {
        assertNull(
            ToolsWebOcrPayloadValidator.parse(
                requestToken = token,
                expectedToken = token,
                requestId = "req_123",
                dataUrl = "data:image/jpeg;base64,%%%bad%%%",
            ),
        )
    }

    @Test
    fun rejectsPayloadLargerThanConfiguredLimit() {
        val tooLarge = "A".repeat(ToolsWebOcrPayloadValidator.MAX_BASE64_CHARS + 4)
        assertNull(
            ToolsWebOcrPayloadValidator.parse(
                requestToken = token,
                expectedToken = token,
                requestId = "req_123",
                dataUrl = "data:image/jpeg;base64,$tooLarge",
            ),
        )
    }
}
