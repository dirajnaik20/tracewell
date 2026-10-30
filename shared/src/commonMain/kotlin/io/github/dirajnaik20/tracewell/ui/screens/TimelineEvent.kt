package io.github.dirajnaik20.tracewell.ui.screens

import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.produceState
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import io.github.dirajnaik20.tracewell.core.LogCollapser
import io.github.dirajnaik20.tracewell.core.LogEvent
import io.github.dirajnaik20.tracewell.core.LogLevel
import io.github.dirajnaik20.tracewell.engine.ChangeKind
import io.github.dirajnaik20.tracewell.engine.DbChange
import io.github.dirajnaik20.tracewell.engine.currentTimeMillis
import io.github.dirajnaik20.tracewell.engine.formatAgo
import io.github.dirajnaik20.tracewell.ui.components.TwGlyph
import kotlinx.coroutines.delay

/** One row of the Overview timeline, ready to draw. */
data class TimelineEvent(
    val title: String,
    val ago: String,
    val tag: String,
    val detail: String,
    val glyph: TwGlyph,
    /** Accent-tinted tile and tag, used for database and network events. */
    val accented: Boolean,
    val before: String? = null,
    val after: String? = null,
    val httpMethod: String? = null,
    val monoTitle: Boolean = false,
)

fun DbChange.toTimelineEvent(now: Long) = TimelineEvent(
    title = summary,
    ago = formatAgo(now - timeMillis),
    tag = "SQLITE",
    detail = detail,
    glyph = when (kind) {
        ChangeKind.Updated -> TwGlyph.Edit
        ChangeKind.Created, ChangeKind.Dropped -> TwGlyph.Schema
        else -> TwGlyph.Table
    },
    accented = true,
    before = before,
    after = after,
)

/**
 * A timeline row that can be drawn for any "now"; kept separate so sorting does not redo on each tick.
 * [key] identifies the row across updates, so rows that were already on screen are reused when new
 * ones arrive above them.
 */
class TimelineEntry(val timeMillis: Long, val key: String, val event: (now: Long) -> TimelineEvent)

private const val TIMELINE_LIMIT = 100

/** Makes each key unique by numbering repeats, since a lazy list refuses duplicates. */
fun uniqueKeys(bases: List<String>): List<String> {
    val seen = HashMap<String, Int>()
    return bases.map { base ->
        val n = seen[base] ?: 0
        seen[base] = n + 1
        if (n == 0) base else "$base#$n"
    }
}

/** Database changes and log lines (Info and above) in one list, newest first. */
fun buildTimeline(changes: List<DbChange>, logs: List<LogEvent>): List<TimelineEntry> {
    class Draft(val timeMillis: Long, val key: String, val event: (Long) -> TimelineEvent)

    val fromChanges = changes.map { change ->
        Draft(change.timeMillis, "c|${change.timeMillis}|${change.table}|${change.summary}|${change.detail}|${change.after}") { change.toTimelineEvent(it) }
    }
    val fromLogs = LogCollapser.collapse(logs.filter { it.level >= LogLevel.Info }).map { group ->
        val line = group.first
        Draft(group.lastTimeMillis, "l|${line.timeMillis}|${line.thread}|${line.tag}|${line.message.hashCode()}") { now ->
            TimelineEvent(
                title = "[${line.tag}] ${line.message}",
                ago = formatAgo(now - group.lastTimeMillis),
                tag = line.level.word.uppercase(),
                detail = if (group.count > 1) "×${group.count}" else "",
                glyph = if (line.level >= LogLevel.Error) TwGlyph.Alert else TwGlyph.Document,
                accented = false,
            )
        }
    }
    val newestFirst = (fromChanges + fromLogs).sortedByDescending { it.timeMillis }.take(TIMELINE_LIMIT)
    val keys = uniqueKeys(newestFirst.map { it.key })
    return newestFirst.mapIndexed { i, d -> TimelineEntry(d.timeMillis, keys[i], d.event) }
}

/**
 * The current time, refreshed every second while the screen is in the foreground. Stops with the
 * lifecycle so a backgrounded app does no work.
 */
@Composable
fun rememberNowMillis(): State<Long> {
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    return produceState(currentTimeMillis(), lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            while (true) {
                value = currentTimeMillis()
                delay(1_000)
            }
        }
    }
}
