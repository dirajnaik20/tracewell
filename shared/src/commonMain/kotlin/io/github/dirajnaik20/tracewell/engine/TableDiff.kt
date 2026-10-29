package io.github.dirajnaik20.tracewell.engine

/**
 * What the tracker remembers about one table between polls. [rows] is only kept for small
 * tables, keyed by primary key (or rowid), so those can be diffed value by value.
 */
internal class TableState(
    val columns: List<String>,
    val keyColumns: List<String>,
    val count: Long,
    val maxRowId: Long?,
    val rows: Map<String, List<String?>>?,
)

internal const val MAX_EVENTS_PER_KIND = 5

/** Compares two snapshots of the whole database. Pure, so it is tested without SQLite. */
internal fun diffTables(now: Long, before: Map<String, TableState>, after: Map<String, TableState>): List<DbChange> {
    val changes = mutableListOf<DbChange>()
    for (name in after.keys.sorted()) {
        val new = after.getValue(name)
        val old = before[name]
        if (old == null) {
            changes += DbChange(now, name, ChangeKind.Created, "Table $name created")
        } else {
            changes += diffTable(now, name, old, new)
        }
    }
    for (name in before.keys.sorted()) {
        if (name !in after) changes += DbChange(now, name, ChangeKind.Dropped, "Table $name dropped")
    }
    return changes
}

private fun diffTable(now: Long, table: String, old: TableState, new: TableState): List<DbChange> {
    val oldRows = old.rows
    val newRows = new.rows
    if (oldRows == null || newRows == null) return diffLargeTable(now, table, old, new)

    val changes = mutableListOf<DbChange>()
    val added = newRows.keys.filter { it !in oldRows }
    val removed = oldRows.keys.filter { it !in newRows }
    changes += rowEvents(now, table, ChangeKind.Added, added, "added to", "added to", new, newRows)
    changes += rowEvents(now, table, ChangeKind.Removed, removed, "removed from", "removed from", old, oldRows)

    val cells = mutableListOf<DbChange>()
    for ((key, newValues) in newRows) {
        val oldValues = oldRows[key] ?: continue
        for (i in newValues.indices) {
            if (newValues[i] != oldValues.getOrNull(i)) {
                cells += DbChange(
                    now, table, ChangeKind.Updated, "$table.${new.columns[i]} mutated",
                    detail = describeKey(new, key),
                    before = oldValues.getOrNull(i) ?: "NULL", after = newValues[i] ?: "NULL",
                )
            }
        }
    }
    changes += if (cells.size <= MAX_EVENTS_PER_KIND) cells
    else listOf(DbChange(now, table, ChangeKind.Changed, "${cells.size} cells changed in $table"))
    return changes
}

private fun rowEvents(
    now: Long, table: String, kind: ChangeKind, keys: List<String>, singular: String, plural: String,
    state: TableState, rows: Map<String, List<String?>>,
): List<DbChange> = when {
    keys.isEmpty() -> emptyList()
    keys.size <= MAX_EVENTS_PER_KIND -> keys.map { key ->
        DbChange(now, table, kind, "Row $singular $table", detail = describeRow(state, key, rows.getValue(key)))
    }
    else -> listOf(DbChange(now, table, kind, "${keys.size} rows $plural $table"))
}

/** Big tables are not read in full, so only inserts and deletes are noticed, without values. */
private fun diffLargeTable(now: Long, table: String, old: TableState, new: TableState): List<DbChange> {
    val delta = new.count - old.count
    return when {
        delta > 0 -> listOf(DbChange(now, table, ChangeKind.Added, rowsPhrase(delta, "added to", table)))
        delta < 0 -> listOf(DbChange(now, table, ChangeKind.Removed, rowsPhrase(-delta, "removed from", table)))
        old.maxRowId != new.maxRowId -> listOf(DbChange(now, table, ChangeKind.Changed, "$table changed"))
        else -> emptyList()
    }
}

private fun rowsPhrase(count: Long, verb: String, table: String) =
    if (count == 1L) "Row $verb $table" else "$count rows $verb $table"

private fun describeKey(state: TableState, key: String): String =
    state.keyColumns.zip(key.split(KEY_SEPARATOR)).joinToString(" · ") { (column, value) -> "$column: $value" }

private fun describeRow(state: TableState, key: String, values: List<String?>): String {
    val keyText = describeKey(state, key)
    if (state.columns.all { it in state.keyColumns }) return keyText
    val others = state.columns.zip(values)
        .filter { (column, _) -> column !in state.keyColumns }
        .take(2)
        .joinToString(" · ") { (column, value) -> "$column: ${value ?: "NULL"}" }
    return if (others.isEmpty()) keyText else "$keyText · $others"
}

internal const val KEY_SEPARATOR = "\u0001"
