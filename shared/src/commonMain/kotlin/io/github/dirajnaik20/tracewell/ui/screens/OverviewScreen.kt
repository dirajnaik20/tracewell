package io.github.dirajnaik20.tracewell.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.dirajnaik20.tracewell.engine.DbChange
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

@Composable
fun OverviewScreen(
    tables: Int,
    changes: List<DbChange>,
    streaming: Boolean,
    onToggleStreaming: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val now by rememberNowMillis()
    Column(
        modifier.fillMaxWidth().verticalScroll(rememberScrollState())
            .padding(horizontal = TracewellSpacing.screenEdge, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        StatusLine(tables = tables, errors = 0, window = "5m", average = "${changes.size} changes")
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 4.dp),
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
            GroupedCard {
                if (changes.isEmpty()) {
                    Text(
                        if (streaming) "Waiting for changes. Anything your app writes to its database shows up here."
                        else "Timeline is paused.",
                        Modifier.padding(16.dp), style = Tracewell.type.body, color = Tracewell.colors.contentSecondary,
                    )
                } else {
                    Column {
                        changes.forEachIndexed { index, change ->
                            if (index > 0) InsetDivider()
                            TimelineRow(change.toTimelineEvent(now))
                        }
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
                    Text(if (healthy) "All systems good" else "$errors errors", style = Tracewell.type.title, color = colors.content)
                    val tablesWord = if (tables == 1) "table" else "tables"
                    val errorsWord = if (errors == 1) "error" else "errors"
                    Text(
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
                Text(average, style = Tracewell.type.mono, color = colors.accent)
            }
        }
    }
}

@Composable
fun TimelineRow(event: TimelineEvent) {
    val colors = Tracewell.colors
    val type = Tracewell.type
    Row(
        Modifier.fillMaxWidth().heightIn(min = 63.dp).pressable(onClickLabel = event.title) {}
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
                    event.httpMethod?.let { Text(it, style = type.monoStrong, color = colors.accent) }
                    Text(
                        event.title,
                        style = if (event.monoTitle) type.monoStrong else if (event.accented) type.bodyStrong else type.body.copy(fontWeight = androidx.compose.ui.text.font.FontWeight.Medium),
                        color = colors.content, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                }
                Text(event.ago, Modifier.padding(start = 8.dp), style = type.caption, color = colors.contentSecondary)
            }
            Row(Modifier.padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                if (event.before != null && event.after != null) {
                    Text(event.before, style = type.mono, color = colors.contentSecondary, textDecoration = TextDecoration.LineThrough)
                    Text("→", style = type.mono, color = colors.accent)
                    Text(event.after, style = type.monoStrong, color = colors.accent)
                } else {
                    Tag(
                        event.tag,
                        background = if (event.accented) colors.accentContainer else colors.tileStrong,
                        foreground = if (event.accented) colors.accent else colors.contentSecondary,
                    )
                    Text(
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
