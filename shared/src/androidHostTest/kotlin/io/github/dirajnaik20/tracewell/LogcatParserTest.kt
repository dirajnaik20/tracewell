package io.github.dirajnaik20.tracewell

import io.github.dirajnaik20.tracewell.capture.LogcatParser
import io.github.dirajnaik20.tracewell.core.LogLevel
import java.util.Calendar
import java.util.TimeZone
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class LogcatParserTest {
    private val utc = TimeZone.getTimeZone("UTC")
    private val now = Calendar.getInstance(utc).apply { clear(); set(2026, Calendar.OCTOBER, 29, 18, 0, 0) }.timeInMillis

    @Test
    fun parsesAThreadtimeLine() {
        val event = LogcatParser.parse("10-29 17:50:19.297 20837 20855 W GOS:PackageUtil: isPackageInstalled failed", now, utc)!!
        assertEquals(LogLevel.Warning, event.level)
        assertEquals("GOS:PackageUtil", event.tag)
        assertEquals("isPackageInstalled failed", event.message)
        assertEquals("20855", event.thread)
        val expected = Calendar.getInstance(utc).apply { clear(); set(2026, Calendar.OCTOBER, 29, 17, 50, 19); set(Calendar.MILLISECOND, 297) }.timeInMillis
        assertEquals(expected, event.timeMillis)
    }

    @Test
    fun keepsColonsInsideTheMessage() {
        val event = LogcatParser.parse("01-02 03:04:05.006  1  2 E Net: failed: timeout: 30s", now, utc)!!
        assertEquals("Net", event.tag)
        assertEquals("failed: timeout: 30s", event.message)
        assertEquals(LogLevel.Error, event.level)
    }

    @Test
    fun ignoresHeadersAndNoise() {
        assertNull(LogcatParser.parse("--------- beginning of main", now, utc))
        assertNull(LogcatParser.parse("", now, utc))
    }

    @Test
    fun aDecemberLineSeenInJanuaryBelongsToLastYear() {
        val january = Calendar.getInstance(utc).apply { clear(); set(2027, Calendar.JANUARY, 1, 0, 0, 5) }.timeInMillis
        val event = LogcatParser.parse("12-31 23:59:59.000  1  2 I T: m", january, utc)!!
        val expected = Calendar.getInstance(utc).apply { clear(); set(2026, Calendar.DECEMBER, 31, 23, 59, 59) }.timeInMillis
        assertEquals(expected, event.timeMillis)
    }

    @Test
    fun sinceArgumentMatchesLogcatTimeFormat() {
        val at = Calendar.getInstance(utc).apply { clear(); set(2026, Calendar.MARCH, 4, 5, 6, 7); set(Calendar.MILLISECOND, 8) }.timeInMillis
        assertEquals("03-04 05:06:07.008", LogcatParser.sinceArgument(at, utc))
    }
}
