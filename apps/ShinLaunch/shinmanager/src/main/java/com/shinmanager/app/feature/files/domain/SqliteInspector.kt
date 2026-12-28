package com.shinmanager.app.feature.files.domain

import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import java.io.File

data class DatabaseTablePreview(
    val tableName: String,
    val columns: List<String>,
    val rows: List<List<String>>,
)

object SqliteInspector {
    private const val MAX_DATABASE_BYTES = 512L * 1024 * 1024
    private const val MAX_TABLES = 500
    private const val MAX_COLUMNS = 32
    private const val MAX_ROWS = 100
    private const val MAX_CELL_CHARS = 512

    fun listTables(file: File): List<String> {
        if (!validDatabaseFile(file)) return emptyList()
        return runCatching {
            SQLiteDatabase.openDatabase(file.absolutePath, null, SQLiteDatabase.OPEN_READONLY).use { db ->
                db.rawQuery(
                    "SELECT name FROM sqlite_master WHERE type='table' AND name NOT LIKE 'sqlite_%' ORDER BY name LIMIT $MAX_TABLES",
                    null,
                ).use { cursor ->
                    buildList {
                        while (cursor.moveToNext()) {
                            val name = cursor.getString(0) ?: continue
                            if (name.isNotBlank()) add(name)
                        }
                    }
                }
            }
        }.getOrDefault(emptyList())
    }

    /** Only one read-only statement is accepted; SQLite itself also opens the database read-only. */
    fun query(file: File, sql: String): DatabaseTablePreview? {
        if (!validDatabaseFile(file) || sql.length !in 1..2048) return null
        val statement = sql.trim().removeSuffix(";").trim()
        if (statement.isEmpty() || statement.contains(';')) return null
        val command = statement.split(Regex("\\s+"), limit = 2).first().uppercase()
        if (command !in setOf("SELECT", "WITH", "EXPLAIN")) return null
        return runCatching {
            SQLiteDatabase.openDatabase(file.absolutePath, null, SQLiteDatabase.OPEN_READONLY).use { db ->
                db.rawQuery(statement, null).use { cursor -> cursor.toPreview("SQL") }
            }
        }.getOrNull()
    }

    fun preview(file: File, tableName: String): DatabaseTablePreview? {
        if (!validDatabaseFile(file) || tableName.isBlank() || tableName.length > 256) return null
        return runCatching {
            SQLiteDatabase.openDatabase(file.absolutePath, null, SQLiteDatabase.OPEN_READONLY).use { db ->
                val safeIdentifier = tableName.replace("\"", "\"\"")
                val columns = db.rawQuery("PRAGMA table_info(\"$safeIdentifier\")", null).use { cursor ->
                    buildList {
                        while (cursor.moveToNext() && size < MAX_COLUMNS) {
                            add(cursor.getString(cursor.getColumnIndexOrThrow("name")))
                        }
                    }
                }
                if (columns.isEmpty()) return null
                db.rawQuery("SELECT * FROM \"$safeIdentifier\" LIMIT $MAX_ROWS", null).use { cursor ->
                    cursor.toPreview(tableName, columns)
                }
            }
        }.getOrNull()
    }

    private fun Cursor.toPreview(tableName: String, knownColumns: List<String>? = null): DatabaseTablePreview {
        val columns = knownColumns ?: columnNames.take(MAX_COLUMNS)
        val rows = buildList {
            while (moveToNext() && size < MAX_ROWS) {
                add(List(minOf(columnCount, MAX_COLUMNS)) { index ->
                    when (getType(index)) {
                        Cursor.FIELD_TYPE_NULL -> "NULL"
                        Cursor.FIELD_TYPE_BLOB -> "[BLOB ${getBlob(index)?.size ?: 0} bytes]"
                        else -> getString(index).orEmpty().take(MAX_CELL_CHARS)
                    }
                })
            }
        }
        return DatabaseTablePreview(tableName, columns, rows)
    }

    private fun validDatabaseFile(file: File): Boolean =
        file.isFile && file.length() in 1..MAX_DATABASE_BYTES
}
