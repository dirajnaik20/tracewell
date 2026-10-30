package io.github.dirajnaik20.tracewell.engine

import androidx.sqlite.SQLiteConnection
import androidx.sqlite.SQLiteDriver

/**
 * Reads a SQLite file through a driver the host platform supplies (the framework driver on
 * Android, never a bundled SQLite). Each call opens its own connection, sets `query_only`
 * so nothing here can write, and closes it again.
 */
class SqliteInspector(
    private val driver: SQLiteDriver,
    private val path: String,
    private val displayName: String,
) : DatabaseInspector {

    override fun readInfo(): DatabaseInfo = withConnection { db ->
        val tables = listTables(db).map { (name, isView) ->
            TableInfo(name, isView, readColumns(db, name), countRows(db, name))
        }
        val pageCount = scalarLong(db, "PRAGMA page_count")
        val pageSize = scalarLong(db, "PRAGMA page_size")
        DatabaseInfo(
            name = displayName,
            path = path,
            sqliteVersion = scalarText(db, "SELECT sqlite_version()"),
            sizeBytes = pageCount * pageSize,
            encoding = scalarText(db, "PRAGMA encoding"),
            tables = tables,
        )
    }

    override fun readPage(table: String, offset: Long, limit: Int): RowPage = withConnection { db ->
        // Only names that exist in sqlite_master are ever interpolated into SQL.
        require(listTables(db).any { it.first == table }) { "Unknown table: $table" }
        val total = countRows(db, table)
        val rows = mutableListOf<List<String?>>()
        var columns = emptyList<String>()
        db.prepare("SELECT * FROM ${Sql.quote(table)} LIMIT ? OFFSET ?").use { stmt ->
            stmt.bindLong(1, limit.toLong())
            stmt.bindLong(2, offset)
            columns = stmt.getColumnNames()
            while (stmt.step()) {
                rows += List(stmt.getColumnCount()) { renderCell(stmt, it) }
            }
        }
        RowPage(columns, rows, offset, total)
    }

    override fun openChangeTracker(): ChangeTracker = SqliteChangeTracker(driver.openReadOnly(path))

    private fun <T> withConnection(block: (SQLiteConnection) -> T): T {
        val db = driver.openReadOnly(path)
        try {
            return block(db)
        } finally {
            db.close()
        }
    }
}
