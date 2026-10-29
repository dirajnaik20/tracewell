package io.github.dirajnaik20.tracewell.engine

data class ColumnInfo(
    val name: String,
    val type: String,
    val notNull: Boolean,
    /** 1-based position in the primary key, or 0 when the column is not part of it. */
    val primaryKeyIndex: Int,
) {
    val isPrimaryKey: Boolean get() = primaryKeyIndex > 0
}

data class TableInfo(
    val name: String,
    val isView: Boolean,
    val columns: List<ColumnInfo>,
    val rowCount: Long,
)

data class DatabaseInfo(
    val name: String,
    val path: String,
    val sqliteVersion: String,
    val sizeBytes: Long,
    val encoding: String,
    val tables: List<TableInfo>,
)

/** One page of rows. Every cell is already rendered to text; null means SQL NULL. */
data class RowPage(
    val columns: List<String>,
    val rows: List<List<String?>>,
    val offset: Long,
    val total: Long,
) {
    val end: Long get() = offset + rows.size
    val hasPrevious: Boolean get() = offset > 0
    val hasNext: Boolean get() = end < total
}

/**
 * Read-only view of a host app's database. Calls block, so run them off the main thread.
 * Everything the UI shows about data comes through here, so a remote inspector (desktop
 * companion) can implement the same interface later.
 */
interface DatabaseInspector {
    fun readInfo(): DatabaseInfo
    fun readPage(table: String, offset: Long, limit: Int): RowPage

    /** Opens a tracker that holds its own connection until closed. */
    fun openChangeTracker(): ChangeTracker
}

enum class ChangeKind { Added, Removed, Updated, Changed, Created, Dropped }

/** One thing the host app did to its database, already worded for the timeline. */
data class DbChange(
    val timeMillis: Long,
    val table: String,
    val kind: ChangeKind,
    /** "Row added to users", "users.role mutated". */
    val summary: String,
    /** Key and values of the row, or an empty string when the table is too big to diff. */
    val detail: String = "",
    val before: String? = null,
    val after: String? = null,
)

/** Notices commits made by other connections. Blocking; call [poll] off the main thread. */
interface ChangeTracker : AutoCloseable {
    /** Changes since the previous call. The first call only records a baseline and returns nothing. */
    fun poll(): List<DbChange>
}
