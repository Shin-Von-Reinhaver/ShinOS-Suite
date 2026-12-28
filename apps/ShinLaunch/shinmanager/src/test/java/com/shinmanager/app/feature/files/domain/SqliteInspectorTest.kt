package com.shinmanager.app.feature.files.domain

import android.database.sqlite.SQLiteDatabase
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.junit.rules.TemporaryFolder

@RunWith(RobolectricTestRunner::class)
class SqliteInspectorTest {
    @get:Rule
    val tmp = TemporaryFolder()

    private fun database(): File {
        val file = File(tmp.root, "sample.db")
        SQLiteDatabase.openOrCreateDatabase(file, null).use { db ->
            db.execSQL("CREATE TABLE \"odd table\" (\"value\" TEXT)")
            db.execSQL("INSERT INTO \"odd table\" (\"value\") VALUES ('hello')")
        }
        return file
    }

    @Test
    fun previewsTableNamesThatContainQuotesOrSpacesSafely() {
        val preview = SqliteInspector.preview(database(), "odd table")

        assertEquals("odd table", preview?.tableName)
        assertEquals(listOf("value"), preview?.columns)
        assertEquals(listOf(listOf("hello")), preview?.rows)
    }

    @Test
    fun acceptsReadOnlyQueriesAndRejectsMutationOrMultipleStatements() {
        val file = database()

        val result = SqliteInspector.query(file, "SELECT value FROM \"odd table\"")

        assertEquals(listOf(listOf("hello")), result?.rows)
        assertNull(SqliteInspector.query(file, "DELETE FROM \"odd table\""))
        assertNull(SqliteInspector.query(file, "SELECT 1; DELETE FROM \"odd table\""))
    }
}
