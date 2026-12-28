package id.shinlaunch.tools

import java.nio.ByteBuffer
import java.nio.charset.CodingErrorAction
import java.util.Base64

internal fun encodeBase64Utf8(value: String): String =
    Base64.getEncoder().encodeToString(value.toByteArray(Charsets.UTF_8))

/** Decodes Base64 text and rejects malformed UTF-8 instead of silently inserting replacement characters. */
internal fun decodeBase64Utf8(value: String): String {
    val compact = value.filterNot { it.isWhitespace() }
    val bytes = try {
        Base64.getDecoder().decode(compact)
    } catch (error: IllegalArgumentException) {
        throw IllegalArgumentException("Input Base64 tidak valid.", error)
    }

    return try {
        Charsets.UTF_8.newDecoder()
            .onMalformedInput(CodingErrorAction.REPORT)
            .onUnmappableCharacter(CodingErrorAction.REPORT)
            .decode(ByteBuffer.wrap(bytes))
            .toString()
    } catch (error: java.nio.charset.CharacterCodingException) {
        throw IllegalArgumentException("Hasil Base64 bukan teks UTF-8 yang valid.", error)
    }
}
