package com.shinmanager.app.feature.system

import com.shinmanager.app.core.datastore.SettingsRepository
import com.shinmanager.app.core.designsystem.ThemeMode
import com.shinmanager.app.feature.files.BookmarkRepository
import com.shinmanager.app.feature.files.domain.SettingsBackupCodec
import com.shinmanager.app.feature.files.domain.SettingsSnapshot
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.first

/** Cadangan/pemulihan pengaturan (tema, Mode Offline, preferensi riwayat, bookmark). Tidak menyentuh file pengguna. */
@Singleton
class BackupRepository @Inject constructor(
    private val settings: SettingsRepository,
    private val bookmarks: BookmarkRepository,
) {
    suspend fun createBackupText(): String = SettingsBackupCodec.encode(
        SettingsSnapshot(
            theme = settings.themeMode.first().name,
            offlineMode = settings.offlineMode.first(),
            historyNames = settings.historyNames.first(),
            bookmarks = bookmarks.bookmarks.first(),
        ),
    )

    suspend fun restore(snapshot: SettingsSnapshot) {
        settings.setThemeMode(ThemeMode.fromName(snapshot.theme))
        settings.setOfflineMode(snapshot.offlineMode)
        settings.setHistoryNames(snapshot.historyNames)
        bookmarks.replaceAll(snapshot.bookmarks)
    }
}
