package com.shinmanager.app.feature.system

import android.content.Context
import com.shinmanager.app.feature.files.domain.ActivityEntry
import com.shinmanager.app.feature.files.domain.ActivityLogCodec
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton

/** Riwayat aktivitas lokal (maks. 500 entri) di folder privat aplikasi. Best-effort: kegagalan menulis tidak mengganggu operasi file. */
@Singleton
class ActivityLogRepository @Inject constructor(
    @ApplicationContext context: Context,
) {
    private val file = File(context.filesDir, "activity.log")
    private val lock = Any()

    fun record(entry: ActivityEntry) = synchronized(lock) {
        write(ActivityLogCodec.append(readLocked(), entry))
    }

    fun load(): List<ActivityEntry> = synchronized(lock) { readLocked() }

    fun clear() = synchronized(lock) {
        file.delete()
        Unit
    }

    private fun readLocked(): List<ActivityEntry> =
        if (file.isFile) {
            try {
                ActivityLogCodec.decode(file.readText())
            } catch (e: IOException) {
                emptyList()
            }
        } else {
            emptyList()
        }

    private fun write(entries: List<ActivityEntry>) {
        val tmp = File(file.parentFile, "activity.log.tmp")
        try {
            tmp.writeText(ActivityLogCodec.encode(entries))
            if (!tmp.renameTo(file)) tmp.delete()
        } catch (e: IOException) {
            tmp.delete()
        }
    }
}
