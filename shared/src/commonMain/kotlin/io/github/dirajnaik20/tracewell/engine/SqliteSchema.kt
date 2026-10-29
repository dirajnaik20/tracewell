package io.github.dirajnaik20.tracewell.engine

import androidx.sqlite.SQLITE_DATA_BLOB
import androidx.sqlite.SQLITE_DATA_FLOAT
import androidx.sqlite.SQLITE_DATA_INTEGER
import androidx.sqlite.SQLITE_DATA_NULL
import androidx.sqlite.SQLiteConnection
import androidx.sqlite.SQLiteDriver
import androidx.sqlite.SQLiteStatement
import androidx.sqlite.execSQL

/** Quoting and cell rendering, kept free of any driver so they can be unit tested. */
internal object Sql {
    /** Quotes an identifier so a name containing quotes or spaces cannot change the statement. */
    fun quote(identifier: String): String = "\"" + identifier.replace("\"", "\"\"") + "\""

    fun truncate(text: String, max: Int = MAX_CELL_CHARS): String =
        if (text.length <= max) text else text.take(max) + "…"

    const val MAX_CELL_CHARS = 200
}

/** Opens a connection that cannot write and gives up quickly when the host holds a lock. */
internal fun SQLiteDriver.openReadOnly(path: String): SQLiteConnection {
    val db = open(path)
    try {
        db.execSQL("PRAGMA query_only = ON")
        db.execSQL("PRAGMA busy_timeout = 250")
    } catch (e: Throwable) {
        db.close()
        throw e
    }
    return db
}

/** Names of user tables and views, hiding SQLite's and Room's own bookkeeping tables. */
internal fun listTables(db: SQLiteConnection): List<Pair<String, Boolean>> {
    val result = mutableListOf<Pair<String, Boolean>>()
    db.prepare(
        "SELECT name, type FROM sqlite_master WHERE type IN ('table', 'view') " +
            "AND name NOT LIKE 'sqlite_%' AND name NOT IN ('android_metadata', 'room_master_table') " +
            "ORDER BY name",
    ).use { stmt ->
        while (stmt.step()) result += stmt.getText(0) to (stmt.getText(1) == "view")
    }
    return result
}

internal fun readColumns(db: SQLiteConnection, table: String): List<ColumnInfo> {
    val result = mutableListOf<ColumnInfo>()
    // table_info columns: cid, name, type, notnull, dflt_value, pk
    db.prepare("PRAGMA table_info(${Sql.quote(table)})").use { stmt ->
        while (stmt.step()) {
            result += ColumnInfo(
                name = stmt.getText(1),
                type = stmt.getText(2),
                notNull = stmt.getLong(3) != 0L,
                primaryKeyIndex = stmt.getLong(5).toInt(),
            )
        }
    }
    return result
}

internal fun countRows(db: SQLiteConnection, table: String): Long =
    scalarLong(db, "SELECT COUNT(*) FROM ${Sql.quote(table)}")

internal fun scalarLong(db: SQLiteConnection, sql: String): Long =
    db.prepare(sql).use { if (it.step()) it.getLong(0) else 0L }

internal fun scalarText(db: SQLiteConnection, sql: String): String =
    db.prepare(sql).use { if (it.step()) it.getText(0) else "" }

internal fun renderCell(stmt: SQLiteStatement, index: Int): String? =
    when (stmt.getColumnType(index)) {
        SQLITE_DATA_NULL -> null
        SQLITE_DATA_INTEGER -> stmt.getLong(index).toString()
        SQLITE_DATA_FLOAT -> stmt.getDouble(index).toString()
        SQLITE_DATA_BLOB -> "<blob ${stmt.getBlob(index).size} bytes>"
        else -> Sql.truncate(stmt.getText(index))
    }
