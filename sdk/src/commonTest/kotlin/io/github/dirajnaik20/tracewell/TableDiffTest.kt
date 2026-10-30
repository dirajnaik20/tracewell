package io.github.dirajnaik20.tracewell

import io.github.dirajnaik20.tracewell.engine.ChangeKind
import io.github.dirajnaik20.tracewell.engine.TableState
import io.github.dirajnaik20.tracewell.engine.diffTables
import io.github.dirajnaik20.tracewell.engine.formatAgo
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class TableDiffTest {
    private val columns = listOf("id", "name", "role")

    private fun small(vararg rows: List<String?>) = TableState(
        columns, listOf("id"), rows.size.toLong(), rows.size.toLong(),
        rows.associateBy { it[0]!! },
    )

    private fun large(count: Long, maxRowId: Long) = TableState(columns, listOf("id"), count, maxRowId, null)

    @Test
    fun noChangeMeansNoEvents() {
        val state = mapOf("users" to small(listOf("1", "Ann", "DEV")))
        assertTrue(diffTables(0, state, state).isEmpty())
    }

    @Test
    fun addedRowReportsKeyAndValues() {
        val before = mapOf("users" to small(listOf("1", "Ann", "DEV")))
        val after = mapOf("users" to small(listOf("1", "Ann", "DEV"), listOf("2", "Bob", "OPS")))
        val change = diffTables(10, before, after).single()
        assertEquals(ChangeKind.Added, change.kind)
        assertEquals("Row added to users", change.summary)
        assertEquals("id: 2 · name: Bob · role: OPS", change.detail)
        assertEquals(10, change.timeMillis)
    }

    @Test
    fun removedRowIsReported() {
        val before = mapOf("users" to small(listOf("1", "Ann", "DEV"), listOf("2", "Bob", "OPS")))
        val after = mapOf("users" to small(listOf("1", "Ann", "DEV")))
        val change = diffTables(0, before, after).single()
        assertEquals(ChangeKind.Removed, change.kind)
        assertEquals("Row removed from users", change.summary)
    }

    @Test
    fun updatedCellShowsBeforeAndAfter() {
        val before = mapOf("users" to small(listOf("1", "Ann", "DEV")))
        val after = mapOf("users" to small(listOf("1", "Ann", null)))
        val change = diffTables(0, before, after).single()
        assertEquals(ChangeKind.Updated, change.kind)
        assertEquals("users.role mutated", change.summary)
        assertEquals("DEV", change.before)
        assertEquals("NULL", change.after)
        assertEquals("id: 1", change.detail)
    }

    @Test
    fun manyAddedRowsCollapseIntoOneEvent() {
        val rows = (1..8).map { listOf("$it", "n$it", "r") }.toTypedArray()
        val change = diffTables(0, mapOf("users" to small()), mapOf("users" to small(*rows))).single()
        assertEquals("8 rows added to users", change.summary)
    }

    @Test
    fun largeTablesOnlyReportCountChanges() {
        val before = mapOf("logs" to large(5000, 5000))
        assertEquals("3 rows added to logs", diffTables(0, before, mapOf("logs" to large(5003, 5003))).single().summary)
        assertEquals("Row removed from logs", diffTables(0, before, mapOf("logs" to large(4999, 5000))).single().summary)
        assertEquals(ChangeKind.Changed, diffTables(0, before, mapOf("logs" to large(5000, 5001))).single().kind)
        assertTrue(diffTables(0, before, before).isEmpty())
    }

    @Test
    fun newAndDroppedTablesAreReported() {
        val kept = small(listOf("1", "Ann", "DEV"))
        val created = diffTables(0, mapOf("a" to kept), mapOf("a" to kept, "b" to kept)).single()
        assertEquals(ChangeKind.Created, created.kind)
        val dropped = diffTables(0, mapOf("a" to kept, "b" to kept), mapOf("a" to kept)).single()
        assertEquals("Table b dropped", dropped.summary)
    }

    @Test
    fun formatsElapsedTime() {
        assertEquals("0s ago", formatAgo(-5))
        assertEquals("4s ago", formatAgo(4_200))
        assertEquals("1m ago", formatAgo(90_000))
        assertEquals("2h ago", formatAgo(2 * 3_600_000L))
    }
}
