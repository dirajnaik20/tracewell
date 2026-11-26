package io.github.dirajnaik20.tracewell.net

import io.github.dirajnaik20.tracewell.core.CrashRecord
import io.github.dirajnaik20.tracewell.engine.formatCount
import kotlin.math.round

data class NotificationContent(
    val title: String,
    val text: String,
    val lines: List<String>,
    val summary: String?,
    val target: Target,
) {
    enum class Target { Network, Logs }
}

object NotificationText {
    private const val CRASH_TITLE = "App crashed last run"
    private const val PATH_LIMIT = 40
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
        val title = "${formatCount(totalSeen)} calls" +
            if (failed == 0) "" else " · ${formatCount(failed.toLong())} failed"
        val lines = calls.sortedWith(newestFirst).take(5).map(::line)
        return NotificationContent(title, "Last: ${lines.first()}", lines, summary, NotificationContent.Target.Network)
    }

    private fun line(call: HttpCall): String {
        val status = when {
            call.state == CallState.Failed -> "Failed"
            call.state == CallState.Pending -> "…"
            else -> call.statusCode?.toString() ?: "…"
        }
        val path = call.path.substringBefore('?').let {
            if (it.length <= PATH_LIMIT) it else it.take(PATH_LIMIT - 1) + "…"
        }
        val duration = when {
            call.state == CallState.Failed && call.statusCode == null -> call.shortError()
            else -> call.durationMillis?.let { if (it < 1_000) "$it ms" else "${round(it / 100.0) / 10} s" } ?: "…"
        }
        return "$status  ${call.method.uppercase()}  $path · $duration"
    }
}
