package id.shinlaunch.ui

import java.util.Base64

internal object ToolsWebOcrPayloadValidator {
    const val MAX_BASE64_CHARS = 8 * 1024 * 1024
    const val MAX_DECODED_BYTES = 6 * 1024 * 1024

    private val requestIdPattern = Regex("^[A-Za-z0-9_-]{1,64}$")
    private val dataUrlPattern = Regex("^data:image/(?:png|jpeg|webp);base64,([A-Za-z0-9+/]*={0,2})$")

    fun isValidRequestId(requestId: String): Boolean =
        requestIdPattern.matches(requestId)

    fun parse(
        requestToken: String,
        expectedToken: String,
        requestId: String,
        dataUrl: String,
    ): ByteArray? {
        if (expectedToken.isBlank() || requestToken != expectedToken) return null
        if (!isValidRequestId(requestId)) return null
        if (dataUrl.length > MAX_BASE64_CHARS + 40) return null

        val match = dataUrlPattern.matchEntire(dataUrl) ?: return null
        val encoded = match.groupValues[1]
        if (encoded.isEmpty() || encoded.length > MAX_BASE64_CHARS || encoded.length % 4 != 0) return null

        return runCatching { Base64.getDecoder().decode(encoded) }
            .getOrNull()
            ?.takeIf { it.isNotEmpty() && it.size <= MAX_DECODED_BYTES }
    }
}
