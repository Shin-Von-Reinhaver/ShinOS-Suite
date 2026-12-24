package com.shinmanager.app.core.datastore

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.shinmanager.app.core.designsystem.ThemeMode
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.settingsDataStore: DataStore<Preferences> by preferencesDataStore(name = "settings")

@Module
@InstallIn(SingletonComponent::class)
object DataStoreModule {
    @Provides
    @Singleton
    fun provideSettingsDataStore(@ApplicationContext context: Context): DataStore<Preferences> =
        context.settingsDataStore
}

/** Preferensi lokal. Tidak ada jaringan, akun, atau telemetri. */
@Singleton
class SettingsRepository @Inject constructor(
    private val store: DataStore<Preferences>,
) {
    private val themeKey = stringPreferencesKey("theme_mode")
    private val offlineKey = booleanPreferencesKey("offline_mode")
    private val historyNamesKey = booleanPreferencesKey("history_names")

    val themeMode: Flow<ThemeMode> = store.data.map { ThemeMode.fromName(it[themeKey]) }

    /** Saat true, fitur Online dinonaktifkan. Belum ada fitur Online di tahap 1; flag ini disiapkan lebih awal. */
    val offlineMode: Flow<Boolean> = store.data.map { it[offlineKey] ?: false }

    /** Bila true, riwayat aktivitas juga menyimpan nama (folder/paket/file). Bawaan: mati. */
    val historyNames: Flow<Boolean> = store.data.map { it[historyNamesKey] ?: false }

    suspend fun setHistoryNames(enabled: Boolean) {
        store.edit { it[historyNamesKey] = enabled }
    }

    suspend fun setThemeMode(mode: ThemeMode) {
        store.edit { it[themeKey] = mode.name }
    }

    suspend fun setOfflineMode(enabled: Boolean) {
        store.edit { it[offlineKey] = enabled }
    }
}
