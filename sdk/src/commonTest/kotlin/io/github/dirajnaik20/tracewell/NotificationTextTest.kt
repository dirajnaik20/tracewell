package io.github.dirajnaik20.tracewell

import io.github.dirajnaik20.tracewell.core.CrashRecord
import io.github.dirajnaik20.tracewell.net.CallState
import io.github.dirajnaik20.tracewell.net.HttpCall
import io.github.dirajnaik20.tracewell.net.NotificationContent
import io.github.dirajnaik20.tracewell.net.NotificationRow
import io.github.dirajnaik20.tracewell.net.NotificationStats
import io.github.dirajnaik20.tracewell.net.NotificationText
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

class NotificationTextTest {
    @Test
    fun noNotificationForAnEmptyStoreWithoutACrash() {
        assertNull(NotificationText.build(emptyList(), 42, null))
    }

    @Test
    fun titleUsesTotalSeenAndCountsOnlyRetainedFailures() {
        val success = call(1)
        val notFound = call(2, code = 404)
        val failure = call(3).copy(state = CallState.Failed, statusCode = null)

        val withoutFailures = assertNotNull(NotificationText.build(listOf(success), 1_042, null))
        assertEquals("1,042 calls", withoutFailures.title)
        val withFailures = assertNotNull(NotificationText.build(listOf(success, notFound, failure), 1_042, crash))
        assertEquals("1,042 calls · 2 failed", withFailures.title)
        assertEquals("App crashed last run · NullPointerException", withFailures.summary)
        assertEquals(NotificationContent.Target.Network, withFailures.target)
    }

    @Test
    fun linesUseShortStatusesAndShowOnlyThePath() {
        val calls = listOf(
            call(5, path = "/posts/1?sensitive=parameter"),
            call(4, path = "/posts/99999", code = 404).copy(durationMillis = 85),
            call(3, path = "/comments").copy(state = CallState.Failed, statusCode = null, error = "SocketTimeoutException"),
            call(2, path = "/users").copy(state = CallState.Pending, statusCode = null, durationMillis = null),
            call(1, path = "/photos").copy(durationMillis = 1_400),
        )
        val content = assertNotNull(NotificationText.build(calls, 42, null))

        assertEquals(
            listOf(
                "200  GET  /posts/1 · 120 ms",
                "404  GET  /posts/99999 · 85 ms",
                "Failed  GET  /comments · timeout",
                "…  GET  /users · …",
                "200  GET  /photos · 1.4 s",
            ),
            content.lines,
        )
        assertEquals("Last: 200  GET  /posts/1 · 120 ms", content.text)
    }

    @Test
    fun expandedLinesAreLimitedToFiveNewestAndPathsToFortyCharacters() {
        val calls = (1L..8L).map { call(it) }.toMutableList()
        calls[7] = call(8, path = "/" + "a".repeat(60))
        val content = assertNotNull(NotificationText.build(calls, 8, null))

        assertEquals(
            listOf("200  GET  /${"a".repeat(38)}… · 120 ms") +
                (7 downTo 4).map { "200  GET  /posts/$it · 120 ms" },
            content.lines,
        )
    }

    @Test
    fun rowsCarryEachPartAndATone() {
        val calls = listOf(
            call(4, path = "/posts/1"),
            call(3, path = "/missing", code = 404).copy(durationMillis = 85),
            call(2, path = "/comments").copy(state = CallState.Failed, statusCode = null, error = "SocketTimeoutException"),
            call(1, path = "/users").copy(state = CallState.Pending, statusCode = null, durationMillis = null),
        )
        val rows = assertNotNull(NotificationText.build(calls, 4, null)).rows

        assertEquals(
            listOf(
                NotificationRow(4, "200", NotificationRow.Tone.Success, "GET", "/posts/1", "120 ms"),
                NotificationRow(3, "404", NotificationRow.Tone.Failure, "GET", "/missing", "85 ms"),
                NotificationRow(2, "Failed", NotificationRow.Tone.Failure, "GET", "/comments", "timeout"),
                NotificationRow(1, "…", NotificationRow.Tone.Pending, "GET", "/users", "…"),
            ),
            rows,
        )
    }

    @Test
    fun statsCountFailuresAndAverageOnlyFinishedCalls() {
        val calls = listOf(
            call(3).copy(durationMillis = 100),
            call(2, code = 500).copy(durationMillis = 2_300),
            call(1).copy(state = CallState.Pending, statusCode = null, durationMillis = 9_999),
        )
        val stats = assertNotNull(NotificationText.build(calls, 1_200, null)?.stats)

        assertEquals(NotificationStats("1,200", 1, "1.2 s"), stats)
        val pendingOnly = listOf(call(1).copy(state = CallState.Pending, statusCode = null, durationMillis = null))
        assertEquals("-", NotificationText.build(pendingOnly, 1, null)?.stats?.average)
    }

    @Test
    fun countIsNeverBelowTheCallsShown() {
        val content = assertNotNull(NotificationText.build(listOf(call(1), call(2)), 0, null))

        assertEquals("2 calls", content.title)
    }

    @Test
    fun onlyACrashOpensLogs() {
        val content = assertNotNull(NotificationText.build(emptyList(), 0, crash))

        assertEquals("App crashed last run", content.title)
        assertEquals("NullPointerException at CartViewModel.kt:42", content.text)
        assertEquals(emptyList(), content.lines)
        assertEquals(NotificationContent.Target.Logs, content.target)
    }

    private fun call(id: Long, path: String = "/posts/$id", code: Int = 200) = HttpCall(
        id = id,
        startMillis = id,
        method = "GET",
        url = "https://example.com$path",
        state = CallState.Done,
        statusCode = code,
        durationMillis = 120,
    )

    private val crash = CrashRecord(
        timeMillis = 123,
        exceptionType = "java.lang.NullPointerException",
        message = null,
        location = "CartViewModel.kt:42 in total",
        stackTrace = emptyList(),
    )
}
