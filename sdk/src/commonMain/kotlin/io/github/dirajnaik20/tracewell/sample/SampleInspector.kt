package io.github.dirajnaik20.tracewell.sample

import io.github.dirajnaik20.tracewell.engine.ChangeTracker
import io.github.dirajnaik20.tracewell.engine.ColumnInfo
import io.github.dirajnaik20.tracewell.engine.DbChange
import io.github.dirajnaik20.tracewell.engine.DatabaseInfo
import io.github.dirajnaik20.tracewell.engine.DatabaseInspector
import io.github.dirajnaik20.tracewell.engine.RowPage
import io.github.dirajnaik20.tracewell.engine.TableInfo

/** Stands in for a real database on platforms that have no driver wired up yet (iOS, previews). */
class SampleInspector : DatabaseInspector {
    private val tables = listOf(
        sampleTable("users", 2840, "id" to 1, "name" to 0, "email" to 0, "role" to 0, "created_at" to 0),
        sampleTable("audit_logs", 3420, "event_id" to 1, "actor" to 0, "action" to 0, "payload_json" to 0),
        sampleTable("cached_preferences", 430, "pref_key" to 1, "raw_value" to 0, "is_encrypted" to 0),
    )

    override fun readInfo() = DatabaseInfo(
        name = "user-vault.db",
        path = "Sample data (no database attached)",
        sqliteVersion = "3.39",
        sizeBytes = 6_500_000,
        encoding = "UTF-8",
        tables = tables,
    )

    override fun readPage(table: String, offset: Long, limit: Int): RowPage {
        val info = tables.first { it.name == table }
        val last = minOf(offset + limit, info.rowCount)
        val rows = (offset until last).map { row -> info.columns.map { "${it.name}_$row" } }
        return RowPage(info.columns.map { it.name }, rows, offset, info.rowCount)
    }

    override fun openChangeTracker() = object : ChangeTracker {
        override fun poll(): List<DbChange> = emptyList()
        override fun close() = Unit
    }

    private fun sampleTable(name: String, rows: Long, vararg columns: Pair<String, Int>) =
        TableInfo(name, false, columns.map { (n, pk) -> ColumnInfo(n, "TEXT", false, pk) }, rows)
}
