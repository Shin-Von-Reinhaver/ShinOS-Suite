package com.shinmanager.app.feature.files

import java.io.IOException
import java.io.InputStream
import java.io.OutputStream

/** Returns null when an APK set's declared byte total is invalid or overflows Long. */
internal fun checkedApkSetSize(sizes: Iterable<Long>): Long? {
    var total = 0L
    for (size in sizes) {
        if (size < 0L || size > Long.MAX_VALUE - total) return null
        total += size
    }
    return total
}

/** Copies exactly the size declared to PackageInstaller and rejects concurrent file growth/shrinkage. */
internal fun copyApkBytesExactly(input: InputStream, output: OutputStream, expectedBytes: Long) {
    if (expectedBytes < 0L) throw IOException("Invalid APK size")
    val buffer = ByteArray(64 * 1024)
    var copied = 0L
    while (true) {
        val count = input.read(buffer)
        if (count < 0) break
        if (count == 0) {
            val value = input.read()
            if (value < 0) break
            if (copied >= expectedBytes) throw IOException("APK changed while being installed")
            output.write(value)
            copied++
            continue
        }
        if (count.toLong() > expectedBytes - copied) {
            throw IOException("APK changed while being installed")
        }
        output.write(buffer, 0, count)
        copied += count.toLong()
    }
    if (copied != expectedBytes) throw IOException("APK changed while being installed")
}
