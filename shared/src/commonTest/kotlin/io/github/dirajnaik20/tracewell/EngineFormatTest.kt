package io.github.dirajnaik20.tracewell

import io.github.dirajnaik20.tracewell.engine.RowPage
import io.github.dirajnaik20.tracewell.engine.Sql
import io.github.dirajnaik20.tracewell.engine.formatBytes
import io.github.dirajnaik20.tracewell.engine.formatCount
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class EngineFormatTest {
    @Test
    fun quoteEscapesEmbeddedQuotes() {
        assertEquals("\"users\"", Sql.quote("users"))
        assertEquals("\"a\"\"b\"", Sql.quote("a\"b"))
        assertEquals("\"x\"\"; DROP TABLE users; --\"", Sql.quote("x\"; DROP TABLE users; --"))
    }

    @Test
    fun truncateKeepsShortTextAndCutsLongText() {
        assertEquals("abc", Sql.truncate("abc"))
        assertEquals("abcd…", Sql.truncate("abcdefgh", max = 4))
    }

    @Test
    fun formatsCountsAndSizes() {
        assertEquals("0", formatCount(0))
        assertEquals("999", formatCount(999))
        assertEquals("2,840", formatCount(2840))
        assertEquals("1,234,567", formatCount(1_234_567))
        assertEquals("512 B", formatBytes(512))
        assertEquals("1.5 KB", formatBytes(1536))
        assertEquals("6.2 MB", formatBytes(6_500_000))
    }

    @Test
    fun pageKnowsItsNeighbours() {
        val first = RowPage(listOf("a"), List(50) { listOf("x") }, offset = 0, total = 120)
        assertFalse(first.hasPrevious)
        assertTrue(first.hasNext)
        val last = RowPage(listOf("a"), List(20) { listOf("x") }, offset = 100, total = 120)
        assertTrue(last.hasPrevious)
        assertFalse(last.hasNext)
    }
}
