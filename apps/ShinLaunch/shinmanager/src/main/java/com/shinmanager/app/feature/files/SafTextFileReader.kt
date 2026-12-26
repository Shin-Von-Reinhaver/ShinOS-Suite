package com.shinmanager.app.feature.files

import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream
import java.nio.ByteBuffer
import java.nio.charset.CodingErrorAction

/** Reads UTF-8 text from a SAF provider while enforcing a limit on actual bytes returned. */
internal fun readUtf8Bounded(
    input: InputStream,
    maxBytes: Int = DEFAULT_MAX_TEXT_BYTES,
): String {
    require(maxBytes >= 0) { "maxBytes must not be negative" }
    val output = ByteArrayOutputStream(minOf(maxBytes, 8 * 1024))
    val buffer = ByteArray(8 * 1024)
    while (true) {
        val count = input.read(buffer)
        if (count < 0) break
        if (count == 0) continue
        if (count > maxBytes - output.size()) {
            throw IOException("Text file exceeds the $maxBytes byte editor limit")
        }
        output.write(buffer, 0, count)
    }
    return Charsets.UTF_8.newDecoder()
        .onMalformedInput(CodingErrorAction.REPORT)
        .onUnmappableCharacter(CodingErrorAction.REPORT)
        .decode(ByteBuffer.wrap(output.toByteArray()))
        .toString()
}

internal const val DEFAULT_MAX_TEXT_BYTES = 2 * 1024 * 1024
