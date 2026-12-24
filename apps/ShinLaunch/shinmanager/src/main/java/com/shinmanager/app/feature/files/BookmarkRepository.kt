package com.shinmanager.app.feature.files

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import com.shinmanager.app.feature.files.domain.BookmarkCodec
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/** Bookmark folder, disimpan lokal di DataStore. */
@Singleton
class BookmarkRepository @Inject constructor(
    private val store: DataStore<Preferences>,
) {
    private val key = stringPreferencesKey("bookmarks")

    val bookmarks: Flow<List<String>> = store.data.map { BookmarkCodec.decode(it[key]) }

    suspend fun add(path: String) {
        store.edit { it[key] = BookmarkCodec.encode(BookmarkCodec.add(BookmarkCodec.decode(it[key]), path)) }
    }

    suspend fun replaceAll(paths: List<String>) {
        store.edit { it[key] = BookmarkCodec.encode(paths) }
    }

    suspend fun remove(path: String) {
        store.edit { it[key] = BookmarkCodec.encode(BookmarkCodec.remove(BookmarkCodec.decode(it[key]), path)) }
    }
}
