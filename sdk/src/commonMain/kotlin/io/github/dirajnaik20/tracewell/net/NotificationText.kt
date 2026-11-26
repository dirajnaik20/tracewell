package io.github.dirajnaik20.tracewell.net

import io.github.dirajnaik20.tracewell.core.CrashRecord
import io.github.dirajnaik20.tracewell.engine.formatCount
import kotlin.math.round

data class NotificationContent(
    val title: String,
    val text: String,
    /** The rows as plain text, for accessibility and for places that can't show the rich layout. */
    val lines: List<String>,
    val summary: String?,
    val target: Target,
    /** The same calls as [lines], split into parts so the notification can style each one. */
    val rows: List<NotificationRow> = emptyList(),
    /** Null when there are no calls. */
    val stats: NotificationStats? = null,
) {
    enum class Target { Network, Logs }
}

/** One call in the notification: `200  GET  /posts/1  120 ms`. */
data class NotificationRow(
    val callId: Long,
    val status: String,
    val tone: Tone,
    val method: String,
    val path: String,
    val duration: String,
) {
    enum class Tone { Success, Failure, Pending }

    val asLine: String get() = "$status  $method  $path · $duration"
}

/** The three tiles at the top of the expanded notification. */
data class NotificationStats(val calls: String, val failed: Int, val average: String)

object NotificationText {
    private const val CRASH_TITLE = "App crashed last run"
    private const val PATH_LIMIT = 40
    private const val MAX_ROWS = 5
    private val newestFirst = compareByDescending<HttpCall> { it.startMillis }.thenByDescending { it.id }

    fun build(calls: List<HttpCall>, totalSeen: Long, crash: CrashRecord?): NotificationContent? {
        val shortType = crash?.exceptionType?.substringAfterLast('.')
        val summary = shortType?.let { "$CRASH_TITLE · $it" }
        if (calls.isEmpty()) {
            if (crash == null) return null
            return NotificationContent(
                title = CRASH_TITLE,
                text = "$shortType at ${crash.location.substringBefore(" in ")}",
                lines = emptyList(),
                summary = summary,
                target = NotificationContent.Target.Logs,
            )
        }

        val failed = calls.count { it.isFailure }
        val count = formatCount(maxOf(totalSeen, calls.size.toLong()))
        val title = "$count calls" + if (failed == 0) "" else " · ${formatCount(failed.toLong())} failed"
        val rows = calls.sortedWith(newestFirst).take(MAX_ROWS).map(::row)
        val lines = rows.map { it.asLine }
        return NotificationContent(
            title = title,
            text = "Last: ${lines.first()}",
            lines = lines,
            summary = summary,
            target = NotificationContent.Target.Network,
            rows = rows,
            stats = NotificationStats(count, failed, average(calls)),
        )
    }

    private fun row(call: HttpCall): NotificationRow {
        val (status, tone) = when {
            call.state == CallState.Failed -> "Failed" to NotificationRow.Tone.Failure
            call.state == CallState.Pending -> "…" to NotificationRow.Tone.Pending
            call.statusCode == null -> "…" to NotificationRow.Tone.Pending
            call.isFailure -> call.statusCode.toString() to NotificationRow.Tone.Failure
            else -> call.statusCode.toString() to NotificationRow.Tone.Success
        }
        val path = call.path.substringBefore('?').let {
            if (it.length <= PATH_LIMIT) it else it.take(PATH_LIMIT - 1) + "…"
        }
        val duration = when {
            call.state == CallState.Failed && call.statusCode == null -> call.shortError()
            else -> call.durationMillis?.let(::duration) ?: "…"
        }
        return NotificationRow(call.id, status, tone, call.method.uppercase(), path, duration)
    }

    /** Mean time of the calls that finished, or "-" while none has. */
    private fun average(calls: List<HttpCall>): String {
        val times = calls.filter { !it.isPending }.mapNotNull { it.durationMillis }
        return if (times.isEmpty()) "-" else duration(times.sum() / times.size)
    }

    private fun duration(millis: Long): String =
        if (millis < 1_000) "$millis ms" else "${round(millis / 100.0) / 10} s"
}
