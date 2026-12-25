package com.shinmanager.app.feature.files

import java.io.IOException
import java.io.InputStream
import java.util.zip.ZipInputStream

data class SafZipEntryInfo(
    val name: String,
    val isDirectory: Boolean,
    val size: Long,
)

object SafZipListingReader {
    const val DEFAULT_MAX_ENTRIES = 10_000
    const val DEFAULT_MAX_EXPANDED_BYTES = 1_073_741_824L

    /** Reads metadata without creating files; actual expanded bytes are counted to limit ZIP bombs. */
    fun read(
        input: InputStream,
        maxEntries: Int = DEFAULT_MAX_ENTRIES,
        maxExpandedBytes: Long = DEFAULT_MAX_EXPANDED_BYTES,
    ): List<SafZipEntryInfo> {
        require(maxEntries > 0 && maxExpandedBytes >= 0)
        val result = ArrayList<SafZipEntryInfo>()
        var total = 0L
        ZipInputStream(input.buffered()).use { zip ->
            while (true) {
                val entry = zip.nextEntry ?: break
                if (result.size >= maxEntries) throw IOException("ZIP contains too many entries")
                var entryBytes = 0L
                if (!entry.isDirectory) {
                    val buffer = ByteArray(32 * 1024)
                    while (true) {
                        val count = zip.read(buffer)
                        if (count < 0) break
                        entryBytes += count
                        total += count
                        if (total > maxExpandedBytes) throw IOException("ZIP expanded data exceeds the listing limit")
                    }
                }
                result += SafZipEntryInfo(entry.name, entry.isDirectory, entryBytes)
                zip.closeEntry()
            }
        }
        return result
    }
}
