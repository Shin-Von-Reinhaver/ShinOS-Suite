package com.shinmanager.app.feature.files.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SystemDataTest {

    private fun entry(t: Long, type: ActivityType = ActivityType.COPY, ok: Boolean = true, count: Int = 3, detail: String = "") =
        ActivityEntry(t, type, ok, count, detail)

    // ---------------- riwayat ----------------

    @Test
    fun activityLineRoundTripsIncludingSpecialCharacters() {
        val e = entry(1_700_000_000_000, ActivityType.RENAME, ok = false, count = 12, detail = "a\tb\nc\\d\re")
        assertEquals(e, ActivityLogCodec.decodeLine(ActivityLogCodec.encodeLine(e)))
        assertEquals(listOf(e), ActivityLogCodec.decode(ActivityLogCodec.encode(listOf(e))))
    }

    @Test
    fun emptyDetailAndEmptyLogWork() {
        val e = entry(5, detail = "")
        assertEquals(e, ActivityLogCodec.decodeLine(ActivityLogCodec.encodeLine(e)))
        assertEquals("", ActivityLogCodec.encode(emptyList()))
        assertEquals(emptyList<ActivityEntry>(), ActivityLogCodec.decode(""))
    }

    @Test
    fun malformedAndUnknownLinesAreIgnored() {
        val good = ActivityLogCodec.encodeLine(entry(1))
        val text = listOf("sampah", "x\tCOPY\t1\t3\t", "1\tTIDAK_ADA\t1\t3\t", "1\tCOPY\t2\t3\t", "1\tCOPY\t1\tabc\t", good).joinToString("\n")
        assertEquals(listOf(entry(1)), ActivityLogCodec.decode(text))
    }

    @Test
    fun appendKeepsOnlyTheNewestEntries() {
        var list = emptyList<ActivityEntry>()
        for (i in 1..7) list = ActivityLogCodec.append(list, entry(i.toLong()), max = 5)
        assertEquals((3L..7L).toList(), list.map { it.time })
    }

    // ---------------- cadangan ----------------

    private val snapshot = SettingsSnapshot(
        theme = "AMOLED",
        offlineMode = true,
        historyNames = false,
        bookmarks = listOf("/storage/emulated/0/DCIM", "/sdcard/a\\b", "/sdcard/dok umum"),
    )

    @Test
    fun backupRoundTrip() {
        val text = SettingsBackupCodec.encode(snapshot)
        assertEquals(BackupDecode.Ok(snapshot), SettingsBackupCodec.decode(text))
    }

    @Test
    fun backupDropsInvalidAndDuplicateBookmarks() {
        val text = SettingsBackupCodec.encode(snapshot.copy(bookmarks = listOf("/a", "/a", "", "/bad\npath")))
        assertEquals(listOf("/a"), (SettingsBackupCodec.decode(text) as BackupDecode.Ok).snapshot.bookmarks)
    }

    @Test
    fun tamperedOrTruncatedBackupsAreCorrupt() {
        val text = SettingsBackupCodec.encode(snapshot)
        val changed = text.replace("theme=AMOLED", "theme=MALICIOUS")
        assertEquals(BackupDecode.Invalid(BackupProblem.CORRUPT), SettingsBackupCodec.decode(changed))

        val noChecksum = text.substring(0, text.indexOf("checksum="))
        assertEquals(BackupDecode.Invalid(BackupProblem.CORRUPT), SettingsBackupCodec.decode(noChecksum))

        assertEquals(BackupDecode.Invalid(BackupProblem.CORRUPT), SettingsBackupCodec.decode(text.dropLast(10)))
    }

    @Test
    fun wrongHeaderVersionAndSizeAreRejected() {
        assertEquals(BackupDecode.Invalid(BackupProblem.NOT_A_BACKUP), SettingsBackupCodec.decode("halo dunia"))
        val future = SettingsBackupCodec.encode(snapshot).replaceFirst("ShinManagerBackup=1", "ShinManagerBackup=99")
        assertEquals(BackupDecode.Invalid(BackupProblem.UNSUPPORTED_VERSION), SettingsBackupCodec.decode(future))
        val huge = "ShinManagerBackup=1\n" + "x".repeat(SettingsBackupCodec.MAX_CHARS)
        assertEquals(BackupDecode.Invalid(BackupProblem.TOO_LARGE), SettingsBackupCodec.decode(huge))
    }

    @Test
    fun missingKeysFallBackToDefaults() {
        val body = "ShinManagerBackup=1\nbookmark=/x\n"
        val sum = java.security.MessageDigest.getInstance("SHA-256").digest(body.toByteArray())
            .joinToString("") { "%02x".format(it.toInt() and 0xff) }
        val decoded = SettingsBackupCodec.decode(body + "checksum=" + sum + "\n") as BackupDecode.Ok
        assertEquals("FUTURISTIC_DARK", decoded.snapshot.theme)
        assertEquals(false, decoded.snapshot.offlineMode)
        assertEquals(listOf("/x"), decoded.snapshot.bookmarks)
    }

    @Test
    fun backupContainsNoFileContentsOrHistory() {
        val text = SettingsBackupCodec.encode(snapshot)
        assertTrue(text.lines().all { it.isEmpty() || it.substringBefore('=') in setOf("ShinManagerBackup", "theme", "offline", "historyNames", "bookmark", "checksum") })
    }
}
