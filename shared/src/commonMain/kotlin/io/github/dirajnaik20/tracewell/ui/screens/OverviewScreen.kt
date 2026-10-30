package io.github.dirajnaik20.tracewell.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import io.github.dirajnaik20.tracewell.ui.components.TwText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.dirajnaik20.tracewell.core.LogEvent
import io.github.dirajnaik20.tracewell.core.LogLevel
import io.github.dirajnaik20.tracewell.engine.DbChange
import io.github.dirajnaik20.tracewell.ui.components.CardRow
import io.github.dirajnaik20.tracewell.ui.components.GroupedCard
import io.github.dirajnaik20.tracewell.ui.components.IconTile
import io.github.dirajnaik20.tracewell.ui.components.InsetDivider
import io.github.dirajnaik20.tracewell.ui.components.LiveDot
import io.github.dirajnaik20.tracewell.ui.components.SectionLabel
import io.github.dirajnaik20.tracewell.ui.components.StatusPill
import io.github.dirajnaik20.tracewell.ui.components.Tag
import io.github.dirajnaik20.tracewell.ui.components.TwGlyph
import io.github.dirajnaik20.tracewell.ui.components.TwIcon
import io.github.dirajnaik20.tracewell.ui.components.pressable
import io.github.dirajnaik20.tracewell.ui.theme.Tracewell
import io.github.dirajnaik20.tracewell.ui.theme.TracewellSpacing

private const val ERROR_WINDOW_MILLIS = 5 * 60_000L

/** The timeline only ever shows 100 rows, so older lines in the buffer are not worth merging. */
private const val RECENT_LOG_LINES = 1_000

@Composable
fun OverviewScreen(
    tables: Int,
    changes: List<DbChange>,
    logs: List<LogEvent>,
    streaming: Boolean,
    onToggleStreaming: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val now = rememberNowMillis()
    val timeline = remember(changes, logs) { buildTimeline(changes, logs.takeLast(RECENT_LOG_LINES)) }
    LazyColumn(
        modifier.fillMaxWidth(),
        contentPadding = PaddingValues(horizontal = TracewellSpacing.screenEdge, vertical = 12.dp),
    ) {
        item {
            val current = now.value
            var recentErrors = 0
            for (line in logs.asReversed()) {
                if (current - line.timeMillis > ERROR_WINDOW_MILLIS) break
                if (line.level >= LogLevel.Error) recentErrors++
            }
            Box(Modifier.padding(bottom = 16.dp)) {
                StatusLine(tables = tables, errors = recentErrors, window = "5m", average = "${changes.size} changes")
            }
        }
        item {
            Row(
                Modifier.fillMaxWidth().padding(start = 4.dp, end = 4.dp, bottom = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                SectionLabel("Live combined timeline")
                Box(
                    Modifier.heightIn(min = TracewellSpacing.minTouchTarget)
                        .pressable(onClickLabel = if (streaming) "Pause timeline" else "Resume timeline", onClick = onToggleStreaming),
                    contentAlignment = Alignment.CenterEnd,
                ) { StatusPill(if (streaming) "Streaming" else "Paused") }
            }
        }
        if (timeline.isEmpty()) {
            item {
                GroupedCard {
                    TwText(
                        if (streaming) "Waiting for activity. Log lines and database changes from your app show up here."
                        else "Timeline is paused.",
                        Modifier.padding(16.dp), style = Tracewell.type.body, color = Tracewell.colors.contentSecondary,
                    )
                }
            }
        } else {
            items(timeline.size, key = { timeline[it].key }, contentType = { "timeline-row" }) { index ->
                CardRow(index, timeline.size) {
                    Column {
                        if (index > 0) InsetDivider()
                        TimelineRow(timeline[index].event(now.value))
                    }
                }
            }
        }
    }
}

@Composable
fun StatusLine(tables: Int, errors: Int, window: String, average: String, modifier: Modifier = Modifier) {
    val colors = Tracewell.colors
    val healthy = errors == 0
    val tone = if (healthy) colors.accent else colors.error
    GroupedCard(modifier) {
        Row(
            Modifier.fillMaxWidth().padding(12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier.size(40.dp).clip(CircleShape).background(if (healthy) colors.accentContainer else colors.errorContainer),
                    contentAlignment = Alignment.Center,
                ) { TwIcon(if (healthy) TwGlyph.Check else TwGlyph.Alert, tone, size = 20.dp) }
                Column {
                    TwText(if (healthy) "All systems good" else "$errors errors", style = Tracewell.type.title, color = colors.content)
                    val tablesWord = if (tables == 1) "table" else "tables"
                    val errorsWord = if (errors == 1) "error" else "errors"
                    TwText(
                        "$tables $tablesWord, $errors $errorsWord in last $window",
                        style = Tracewell.type.body, color = colors.contentSecondary,
                        maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            Row(
                Modifier.padding(start = 8.dp).clip(CircleShape).background(colors.tile).padding(horizontal = 8.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                LiveDot(colors.accent, 4.dp)
                TwText(average, style = Tracewell.type.mono, color = colors.accent)
            }
        }
    }
}

@Composable
fun TimelineRow(event: TimelineEvent) {
    val colors = Tracewell.colors
    val type = Tracewell.type
    Row(
        // Not pressable yet: there is no detail view to open, and a tap target that does nothing
        // costs an animation and a coroutine per row.
        Modifier.fillMaxWidth().heightIn(min = 63.dp)
            .padding(12.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconTile(
            event.glyph,
            tileColor = if (event.accented) colors.tile else colors.tileStrong,
            tint = colors.content,
        )
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    event.httpMethod?.let { TwText(it, style = type.monoStrong, color = colors.accent) }
                    TwText(
                        event.title,
                        style = if (event.monoTitle) type.monoStrong else if (event.accented) type.bodyStrong else type.bodyMedium,
                        color = colors.content, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                }
                TwText(event.ago, Modifier.padding(start = 8.dp), style = type.caption, color = colors.contentSecondary)
            }
            Row(Modifier.padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                if (event.before != null && event.after != null) {
                    TwText(event.before, style = type.mono, color = colors.contentSecondary, textDecoration = TextDecoration.LineThrough)
                    TwText("→", style = type.mono, color = colors.accent)
                    TwText(event.after, style = type.monoStrong, color = colors.accent)
                } else {
                    Tag(
                        event.tag,
                        background = if (event.accented) colors.accentContainer else colors.tileStrong,
                        foreground = if (event.accented) colors.accent else colors.contentSecondary,
                    )
                    TwText(
                        event.detail,
                        style = if (event.httpMethod != null) type.caption else type.mono,
                        color = colors.contentSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
        TwIcon(TwGlyph.Chevron, colors.contentSecondary, size = 14.dp)
    }
}
