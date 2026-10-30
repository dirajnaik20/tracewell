package io.github.dirajnaik20.tracewell

import io.github.dirajnaik20.tracewell.core.CrashRecord
import io.github.dirajnaik20.tracewell.core.CrashSummarizer
import io.github.dirajnaik20.tracewell.core.LogCollapser
import io.github.dirajnaik20.tracewell.core.LogEvent
import io.github.dirajnaik20.tracewell.core.LogLevel
import io.github.dirajnaik20.tracewell.core.LogRingBuffer
import io.github.dirajnaik20.tracewell.core.PromptBuilder
import io.github.dirajnaik20.tracewell.core.TableContext
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class SharedCommonTest {
    private fun line(t: Long, msg: String = "boom", level: LogLevel = LogLevel.Warning) =
        LogEvent(t, level, "Tag", msg)

    private fun crash(type: String, message: String? = null) =
        CrashRecord(0, type, message, "Foo.kt:1", listOf("at Foo"))

    @Test
    fun identicalLinesInsideWindowCollapse() {
        val groups = LogCollapser.collapse(listOf(line(0), line(500), line(1_000), line(1_500, "other")))
        assertEquals(2, groups.size)
        assertEquals(3, groups[0].count)
        assertEquals(1, groups[1].count)
    }

    @Test
    fun identicalLinesOutsideWindowStaySeparate() {
        val groups = LogCollapser.collapse(listOf(line(0), line(10_000)))
        assertEquals(2, groups.size)
    }

    @Test
    fun ringBufferKeepsNewest() {
        val buffer = LogRingBuffer(capacity = 3)
        repeat(5) { buffer.add(line(it.toLong(), "m$it")) }
        assertEquals(listOf("m2", "m3", "m4"), buffer.snapshot().map { it.message })
    }

    @Test
    fun knownCrashGetsPlainLanguageSummary() {
        val summary = CrashSummarizer.summarize(crash("java.lang.NullPointerException"))
        assertTrue(summary.matchedRule)
        assertEquals("NullPointerException", summary.headline)
        assertTrue(summary.whatHappened.startsWith("Your app tried to use something that was empty"))
    }

    @Test
    fun unknownCrashFallsBackToGenericSummary() {
        val summary = CrashSummarizer.summarize(crash("com.acme.WeirdException"))
        assertFalse(summary.matchedRule)
    }

    @Test
    fun promptMasksPrivateColumnsByDefault() {
        val table = TableContext("users", listOf("id", "email"), listOf(mapOf("id" to "1", "email" to "a@b.co")))
        val c = crash("java.lang.NullPointerException")
        val summary = CrashSummarizer.summarize(c)
        val masked = PromptBuilder.build(c, summary, emptyList(), table)
        assertFalse(masked.contains("a@b.co"))
        assertTrue(masked.contains(PromptBuilder.MASK))
        val open = PromptBuilder.build(c, summary, emptyList(), table, includePrivate = true)
        assertTrue(open.contains("a@b.co"))
    }
}
