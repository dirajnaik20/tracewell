package io.github.dirajnaik20.tracewell.engine

import androidx.sqlite.SQLiteConnection
import kotlin.time.Clock

/**
 * Reads `PRAGMA data_version` on one long-lived read connection. That number only moves when a
 * different connection (the host app) commits, so an idle database costs a single cheap query.
 * When it moves, each table's row count and highest rowid are compared with the last values, and
 * tables of at most [smallTableRows] rows are also diffed row by row to get the values.
 */
internal class SqliteChangeTracker(
    private val db: SQLiteConnection,
    private val clock: () -> Long = { Clock.System.now().toEpochMilliseconds() },
    private val smallTableRows: Int = 1000,
) : ChangeTracker {
    private var version: Long? = null
    private var known: Map<String, TableState> = emptyMap()

    override fun poll(): List<DbChange> {
        val current = scalarLong(db, "PRAGMA data_version")
        if (current == version) return emptyList()
        val isBaseline = version == null
        version = current

        val next = listTables(db).filter { !it.second }.associate { (name, _) -> name to readState(name) }
        val changes = if (isBaseline) emptyList() else diffTables(clock(), known, next)
        known = next
        return changes
    }

    override fun close() = db.close()

    private fun readState(table: String): TableState {
        val columns = readColumns(db, table)
        val keyColumns = columns.filter { it.isPrimaryKey }.sortedBy { it.primaryKeyIndex }.map { it.name }
        val count = countRows(db, table)
        // WITHOUT ROWID tables have no rowid to ask for.
        val maxRowId = try {
            db.prepare("SELECT MAX(rowid) FROM ${Sql.quote(table)}").use { if (it.step() && !it.isNull(0)) it.getLong(0) else null }
        } catch (e: Exception) {
            null
        }
        val rows = if (count <= smallTableRows) readRows(table, columns.map { it.name }, keyColumns) else null
        return TableState(columns.map { it.name }, keyColumns.ifEmpty { listOf("rowid") }, count, maxRowId, rows)
    }

    private fun readRows(table: String, columns: List<String>, keyColumns: List<String>): Map<String, List<String?>> {
        val usesRowId = keyColumns.isEmpty()
        val keyIndexes = keyColumns.map { columns.indexOf(it) }
        val sql = if (usesRowId) "SELECT rowid, * FROM ${Sql.quote(table)}" else "SELECT * FROM ${Sql.quote(table)}"
        val skip = if (usesRowId) 1 else 0
        val rows = LinkedHashMap<String, List<String?>>()
        db.prepare(sql).use { stmt ->
            while (stmt.step()) {
                val values = List(columns.size) { renderCell(stmt, it + skip) }
                val key = if (usesRowId) stmt.getLong(0).toString() else keyIndexes.joinToString(KEY_SEPARATOR) { values[it] ?: "NULL" }
                rows[key] = values
            }
        }
        return rows
    }
}
