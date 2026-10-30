package io.github.dirajnaik20.tracewell

import io.github.dirajnaik20.tracewell.core.CrashCodec
import io.github.dirajnaik20.tracewell.core.CrashRecord
import io.github.dirajnaik20.tracewell.core.LogEvent
import io.github.dirajnaik20.tracewell.core.LogIntake
import io.github.dirajnaik20.tracewell.core.LogLevel
import io.github.dirajnaik20.tracewell.engine.ChangeKind
import io.github.dirajnaik20.tracewell.engine.DbChange
import io.github.dirajnaik20.tracewell.ui.screens.buildTimeline
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class LogCaptureTest {
    private fun line(time: Long, message: String = "m", level: LogLevel = LogLevel.Info) =
        LogEvent(time, level, "Tag", message)

    @Test
    fun intakeKeepsIdenticalLinesFromTheSameMillisecond() {
        val intake = LogIntake()
        intake.startSession()
        repeat(3) { assertTrue(intake.accept(line(100))) }
        assertEquals(3, intake.size)
    }

    @Test
    fun intakeSkipsReplayedHistoryAfterARestart() {
        val intake = LogIntake()
        intake.startSession()
        listOf(line(100, "a"), line(200, "b"), line(200, "b")).forEach(intake::accept)

        // The platform log replays from just before the last line we saw.
        intake.startSession()
        assertFalse(intake.accept(line(100, "a")))
        assertFalse(intake.accept(line(200, "b")))
        assertFalse(intake.accept(line(200, "b")))
        assertTrue(intake.accept(line(200, "b")), "a third identical line is genuinely new")
        assertTrue(intake.accept(line(300, "c")))
        assertEquals(listOf("a", "b", "b", "b", "c"), intake.snapshot().map { it.message })
    }

    @Test
    fun clearEmptiesTheBufferButNotTheMemoryOfWhatWasSeen() {
        val intake = LogIntake()
        intake.startSession()
        intake.accept(line(100))
        intake.clear()
        intake.startSession()
        assertFalse(intake.accept(line(100)))
        assertEquals(0, intake.size)
    }

    @Test
    fun crashRecordSurvivesEncodingWithOddText() {
        val crash = CrashRecord(
            timeMillis = 1_700_000_000_123,
            exceptionType = "java.lang.IllegalStateException",
            message = "line one\nline two with \\ backslash and = sign",
            location = "ProfileView.kt:142 in renderAvatar",
            stackTrace = listOf("java.lang.IllegalStateException: boom", "\tat a.B.c(B.kt:1)", "Caused by: x"),
        )
        assertEquals(crash, CrashCodec.decode(CrashCodec.encode(crash)))
    }

    @Test
    fun crashWithNoMessageStaysNull() {
        val crash = CrashRecord(1, "E", null, "L", listOf("E"))
        assertNull(CrashCodec.decode(CrashCodec.encode(crash))?.message)
        // A message that happens to look like the marker is not mistaken for "no message".
        val odd = crash.copy(message = "\\-")
        assertEquals("\\-", CrashCodec.decode(CrashCodec.encode(odd))?.message)
    }

    @Test
    fun tornCrashFilesAreIgnored() {
        assertNull(CrashCodec.decode(""))
        assertNull(CrashCodec.decode("tracewell-crash-v1\ntime=5\n"))
        assertNull(CrashCodec.decode("something else\n---\n"))
    }

    @Test
    fun timelineMergesLogsAndChangesNewestFirst() {
        val changes = listOf(DbChange(300, "users", ChangeKind.Added, "Row added to users"))
        val logs = listOf(
            line(100, "old"), line(200, "dup"), line(210, "dup"), line(400, "debug only", LogLevel.Debug),
            line(500, "boom", LogLevel.Error),
        )
        val titles = buildTimeline(changes, logs).map { it.event(1_000) }
        assertEquals(listOf("[Tag] boom", "Row added to users", "[Tag] dup", "[Tag] old"), titles.map { it.title })
        assertEquals("×2", titles[2].detail)
        assertEquals("ERROR", titles[0].tag.uppercase().take(5))
    }
}
