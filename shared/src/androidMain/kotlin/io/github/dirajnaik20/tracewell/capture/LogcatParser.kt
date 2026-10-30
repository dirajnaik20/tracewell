package io.github.dirajnaik20.tracewell.capture

import io.github.dirajnaik20.tracewell.core.LogEvent
import io.github.dirajnaik20.tracewell.core.LogLevel
import java.util.Calendar
import java.util.TimeZone

/** Parses `logcat -v threadtime` lines: `MM-DD HH:MM:SS.mmm  PID  TID L TAG: message`. */
internal object LogcatParser {
    private val line = Regex("""^(\d\d)-(\d\d) (\d\d):(\d\d):(\d\d)\.(\d{3})\s+(\d+)\s+(\d+)\s+([VDIWEFA])\s+(.*?)\s*: (.*)$""")

    /** Returns null for headers like `--------- beginning of main` and anything else unrecognised. */
    fun parse(text: String, nowMillis: Long, zone: TimeZone = TimeZone.getDefault()): LogEvent? {
        val m = line.matchEntire(text) ?: return null
        val g = m.groupValues
        return LogEvent(
            timeMillis = toMillis(g[1].toInt(), g[2].toInt(), g[3].toInt(), g[4].toInt(), g[5].toInt(), g[6].toInt(), nowMillis, zone),
            level = when (g[9]) {
                "V" -> LogLevel.Verbose
                "D" -> LogLevel.Debug
                "I" -> LogLevel.Info
                "W" -> LogLevel.Warning
                "E" -> LogLevel.Error
                else -> LogLevel.Fatal
            },
            tag = g[10],
            message = g[11],
            thread = g[8],
        )
    }

    /** The log has no year, so assume this one, or last year if that would land in the future (New Year). */
    private fun toMillis(month: Int, day: Int, hour: Int, minute: Int, second: Int, millis: Int, nowMillis: Long, zone: TimeZone): Long {
        val year = Calendar.getInstance(zone).apply { timeInMillis = nowMillis }.get(Calendar.YEAR)
        fun at(y: Int) = Calendar.getInstance(zone).apply {
            clear()
            set(y, month - 1, day, hour, minute, second)
            set(Calendar.MILLISECOND, millis)
        }.timeInMillis
        val candidate = at(year)
        return if (candidate > nowMillis + 24 * 3_600_000L) at(year - 1) else candidate
    }

    /** The `-T` argument that makes logcat start at [millis]. */
    fun sinceArgument(millis: Long, zone: TimeZone = TimeZone.getDefault()): String {
        val c = Calendar.getInstance(zone).apply { timeInMillis = millis }
        fun two(n: Int) = n.toString().padStart(2, '0')
        return "${two(c.get(Calendar.MONTH) + 1)}-${two(c.get(Calendar.DAY_OF_MONTH))} " +
            "${two(c.get(Calendar.HOUR_OF_DAY))}:${two(c.get(Calendar.MINUTE))}:${two(c.get(Calendar.SECOND))}." +
            c.get(Calendar.MILLISECOND).toString().padStart(3, '0')
    }
}
