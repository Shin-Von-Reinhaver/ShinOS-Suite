package com.shinmanager.app.feature.files

import java.io.IOException
import java.io.InputStream
import java.util.zip.ZipInputStream

internal fun nextZipExpandedByteTotal(total: Long, count: Int, maxBytes: Long): Long {
    if (total < 0L || maxBytes < 0L || total > maxBytes || count < 0) {
        throw IOException("Invalid ZIP expanded-byte counter or limit")
    }
    val amount = count.toLong()
    if (amount > maxBytes - total) {
        throw IOException("ZIP expanded data exceeds the listing limit")
    }
    return total + amount
}

data class SafZipEntryInfo(
    val name: String,
    val isDirectory: Boolean,
    val size: Long,
)

object SafZipListingReader {
    const val DEFAULT_MAX_ENTRIES = 10_000
    const val DEFAULT_MAX_EXPANDED_BYTES = 1_073_741_824L

    /** Reads metadata without creating files; counts actual expanded bytes for every entry. */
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
                val buffer = ByteArray(32 * 1024)
                // Drain directory entries too: malformed archives can store data in them.
                // Counting only regular files would let such entries bypass the expansion cap.
                while (true) {
                    val count = zip.read(buffer)
                    if (count < 0) break
                    total = nextZipExpandedByteTotal(total, count, maxExpandedBytes)
                    entryBytes += count.toLong()
                }
                result += SafZipEntryInfo(
                    name = entry.name,
                    isDirectory = entry.isDirectory,
                    size = if (entry.isDirectory) 0L else entryBytes,
                )
                zip.closeEntry()
            }
        }
        return result
    }
}
