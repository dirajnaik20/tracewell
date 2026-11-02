package io.github.dirajnaik20.tracewell.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import io.github.dirajnaik20.tracewell.ui.components.TwText
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.dirajnaik20.tracewell.core.CrashRecord
import io.github.dirajnaik20.tracewell.core.CrashSummarizer
import io.github.dirajnaik20.tracewell.core.LogCollapser
import io.github.dirajnaik20.tracewell.core.LogEvent
import io.github.dirajnaik20.tracewell.core.LogFilter
import io.github.dirajnaik20.tracewell.core.LogGroup
import io.github.dirajnaik20.tracewell.core.LogLevel
import io.github.dirajnaik20.tracewell.core.LogQuery
import io.github.dirajnaik20.tracewell.core.TagStat
import io.github.dirajnaik20.tracewell.core.tagStats
import io.github.dirajnaik20.tracewell.core.PromptBuilder
import io.github.dirajnaik20.tracewell.engine.formatAgo
import io.github.dirajnaik20.tracewell.engine.formatCount
import io.github.dirajnaik20.tracewell.ui.components.CardRow
import io.github.dirajnaik20.tracewell.ui.components.GroupedCard
import io.github.dirajnaik20.tracewell.ui.components.InsetDivider
import io.github.dirajnaik20.tracewell.ui.components.LiveDot
import io.github.dirajnaik20.tracewell.ui.components.Tag
import io.github.dirajnaik20.tracewell.ui.components.TwChip
import io.github.dirajnaik20.tracewell.ui.components.TwGlyph
import io.github.dirajnaik20.tracewell.ui.components.TwIcon
import io.github.dirajnaik20.tracewell.ui.components.TwSearchField
import io.github.dirajnaik20.tracewell.ui.components.TwSegmented
import io.github.dirajnaik20.tracewell.ui.components.pressable
import io.github.dirajnaik20.tracewell.ui.theme.Tracewell
import io.github.dirajnaik20.tracewell.ui.theme.TracewellSpacing

/** The list is drawn eagerly, so only the newest rows are shown; the buffer keeps the rest. */
private const val MAX_ROWS = 200
private const val BUFFER_CAPACITY = 5_000

@Composable
fun LogsScreen(
    lines: List<LogEvent>,
    crash: CrashRecord?,
    captureError: String?,
    live: Boolean,
    query: LogQuery,
    onQueryChange: ((LogQuery) -> LogQuery) -> Unit,
    onClear: () -> Unit,
    onDismissCrash: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = Tracewell.colors
    val now = rememberNowMillis()
    val rows = remember(lines, query) {
        LogCollapser.collapse(lines.filter(query::accepts)).asReversed().take(MAX_ROWS)
    }
    // What the filters are hiding. Without this the screen just looks empty and it seems nothing is captured.
    val hiddenByLevel = remember(lines, query) { query.hiddenByLevel(lines) }
    val hiddenSystem = remember(lines, query) { query.hiddenAsSystem(lines) }
    val chips = remember(lines, query) { query.chipTags(lines) }
    val rowKeys = remember(rows) {
        uniqueKeys(rows.map { "${it.first.timeMillis}|${it.first.thread}|${it.first.tag}|${it.first.message.hashCode()}" })
    }
    val toggleTag = { tag: String ->
        onQueryChange { q -> q.copy(tags = if (tag in q.tags) q.tags - tag else q.tags + tag) }
    }

    LazyColumn(
        modifier.fillMaxWidth(),
        contentPadding = PaddingValues(horizontal = TracewellSpacing.screenEdge, vertical = 12.dp),
    ) {
        item { Section { TwSearchField(query.text, "Filter logs or tags...", { text -> onQueryChange { it.copy(text = text) } }) } }
        item { Section { TwSegmented(LogFilter.entries, query.level, { it.label }, { level -> onQueryChange { it.copy(level = level) } }) } }
        item {
            Section {
                TagChipsRow(
                    chips = chips, query = query,
                    onToggle = toggleTag,
                    onClearTags = { onQueryChange { it.copy(tags = emptySet()) } },
                )
            }
        }
        item {
            Section {
                SystemLogsSwitch(
                    hideSystem = query.hideSystem, hidden = hiddenSystem,
                    onChange = { on -> onQueryChange { it.copy(hideSystem = on) } },
                )
            }
        }
        item {
            Section { Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (live) {
                        LiveDot(colors.accent, 4.dp)
                        TwText("LIVE TAIL STREAM", style = Tracewell.type.sectionLabel, color = colors.accent)
                    } else {
                        TwText("PAUSED", style = Tracewell.type.sectionLabel, color = colors.contentSecondary)
                    }
                }
                TwText(
                    "Buffer: ${formatCount(lines.size.toLong())} / ${formatCount(BUFFER_CAPACITY.toLong())} lines",
                    style = Tracewell.type.mono, color = colors.contentSecondary,
                )
            } }
        }
        captureError?.let { message ->
            item { Section { TwText("Log capture stopped: $message", style = Tracewell.type.mono, color = colors.error) } }
        }
        if (hiddenByLevel > 0) {
            item {
                Section { HiddenLinesNotice(hiddenByLevel, query.level, onShowAll = { onQueryChange { it.copy(level = LogFilter.All) } }) }
            }
        }
        if (crash != null) item { Section { CrashCard(crash, lines, now.value, onDismissCrash) } }
        item {
            Section { Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    TwText("Structured Stream", style = Tracewell.type.title, color = colors.content)
                    Tag(formatCount(rows.size.toLong()), background = colors.accentContainer, foreground = colors.accent)
                }
                Box(
                    Modifier.heightIn(min = TracewellSpacing.minTouchTarget).pressable(onClickLabel = "Clear log lines", onClick = onClear),
                    contentAlignment = Alignment.CenterEnd,
                ) { TwText("Clear", style = Tracewell.type.captionStrong, color = colors.accent) }
            } }
        }
        if (rows.isEmpty()) {
            item {
                GroupedCard {
                    TwText(
                        if (lines.isEmpty()) "No log lines yet." else "No log lines match.",
                        Modifier.padding(16.dp), style = Tracewell.type.body, color = colors.contentSecondary,
                    )
                }
            }
        } else {
            items(rows.size, key = { rowKeys[it] }, contentType = { "log-row" }) { index ->
                CardRow(index, rows.size) {
                    Column {
                        if (index > 0) InsetDivider(startInset = 12.dp)
                        LogRow(rows[index], now.value)
                    }
                }
            }
        }
    }
}

/** Space below a block, in place of list spacing, so the rows of the stream can sit flush against each other. */
@Composable
private fun Section(content: @Composable () -> Unit) {
    Box(Modifier.padding(bottom = 16.dp)) { content() }
}

/** A scrolling row of the busiest tags. Tapping chooses a tag; several can be chosen. "All" clears the choice. */
@Composable
private fun TagChipsRow(
    chips: List<TagStat>,
    query: LogQuery,
    onToggle: (String) -> Unit,
    onClearTags: () -> Unit,
) {
    Row(
        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TwChip("All", selected = query.tags.isEmpty(), onClick = onClearTags)
        chips.forEach { stat ->
            TwChip(
                label = stat.tag, count = stat.count, selected = stat.tag in query.tags,
                warning = stat.problems > 0,
                onClick = { onToggle(stat.tag) },
            )
        }
    }
}

/** Android writes a lot of its own lines (Choreographer, HWUI...). This hides them so the app's own lines stand out. */
@Composable
private fun SystemLogsSwitch(hideSystem: Boolean, hidden: Int, onChange: (Boolean) -> Unit) {
    val colors = Tracewell.colors
    Row(
        Modifier.fillMaxWidth().heightIn(min = TracewellSpacing.minTouchTarget).background(colors.tile, RoundedCornerShape(10.dp))
            .padding(start = 12.dp, end = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f).padding(vertical = 8.dp)) {
            TwText("Hide system logs", style = Tracewell.type.bodyStrong, color = colors.content)
            TwText(
                when {
                    !hideSystem -> "Showing everything Android writes for your app"
                    hidden > 0 -> "${formatCount(hidden.toLong())} lines from Android itself hidden"
                    else -> "Lines from Android itself, such as Choreographer and HWUI"
                },
                style = Tracewell.type.caption, color = colors.contentSecondary,
            )
        }
        Switch(
            checked = hideSystem, onCheckedChange = onChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = colors.onAccent, checkedTrackColor = colors.accent,
                uncheckedThumbColor = colors.contentSecondary, uncheckedTrackColor = colors.tileStrong,
                uncheckedBorderColor = colors.divider,
            ),
        )
    }
}

/** Says how many lines the level filter hides, with one tap to show them. */
@Composable
private fun HiddenLinesNotice(hidden: Int, filter: LogFilter, onShowAll: () -> Unit) {
    val colors = Tracewell.colors
    val what = if (filter == LogFilter.ErrorsAndWarnings) "info and debug" else "debug and verbose"
    Row(
        Modifier.fillMaxWidth().heightIn(min = TracewellSpacing.minTouchTarget).clip(RoundedCornerShape(10.dp))
            .background(colors.tile)
            .pressable(onClickLabel = "Show all log lines", onClick = onShowAll)
            .padding(horizontal = 12.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TwText(
            "${formatCount(hidden.toLong())} $what lines hidden by the filter",
            Modifier.weight(1f), style = Tracewell.type.caption, color = colors.contentSecondary,
        )
        TwText("Show all", Modifier.padding(start = 8.dp), style = Tracewell.type.captionStrong, color = colors.accent)
    }
}

@Composable
private fun CrashCard(crash: CrashRecord, lines: List<LogEvent>, now: Long, onDismiss: () -> Unit) {
    val colors = Tracewell.colors
    val summary = remember(crash) { CrashSummarizer.summarize(crash) }
    val clipboard = LocalClipboardManager.current
    var traceOpen by remember { mutableStateOf(false) }
    var copied by remember { mutableStateOf(false) }

    GroupedCard {
        Column {
            Row(
                Modifier.fillMaxWidth().background(colors.errorContainer).padding(16.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TwIcon(TwGlyph.Alert, colors.error, size = 32.dp)
                Column(Modifier.weight(1f)) {
                    TwText("Error · ${summary.headline}", style = Tracewell.type.title, color = colors.error)
                    TwText(crash.location, style = Tracewell.type.mono, color = colors.contentSecondary, maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
                Tag(formatAgo(now - crash.timeMillis), background = colors.errorContainer, foreground = colors.error)
            }
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                        TwIcon(TwGlyph.Bulb, colors.accent, size = 16.dp)
                        TwText("Plain-English Diagnostic", style = Tracewell.type.bodyStrong, color = colors.content)
                    }
                    Box(
                        Modifier.heightIn(min = TracewellSpacing.minTouchTarget).pressable(onClickLabel = "Dismiss crash", onClick = onDismiss),
                        contentAlignment = Alignment.CenterEnd,
                    ) { TwText("Dismiss", style = Tracewell.type.captionStrong, color = colors.accent) }
                }
                TwText(summary.whatHappened, style = Tracewell.type.body, color = colors.content)
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    ActionButton(
                        if (copied) "Copied" else "Copy for AI", TwGlyph.Copy, primary = true, modifier = Modifier.weight(1f),
                    ) {
                        clipboard.setText(AnnotatedString(PromptBuilder.build(crash, summary, lines)))
                        copied = true
                    }
                }
                TwText(
                    "Prompts formatted with the last ${PromptBuilder.CONTEXT_LINES} log lines",
                    Modifier.fillMaxWidth(), style = Tracewell.type.caption, color = colors.contentSecondary,
                )
            }
            InsetDivider(startInset = 0.dp)
            Row(
                Modifier.fillMaxWidth().heightIn(min = TracewellSpacing.minTouchTarget)
                    .pressable(onClickLabel = if (traceOpen) "Collapse stack trace" else "Expand stack trace") { traceOpen = !traceOpen }
                    .padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TwText("Full Stack Trace (${crash.stackTrace.size} lines)", style = Tracewell.type.bodyStrong, color = colors.content)
                TwIcon(TwGlyph.ChevronDown, colors.contentSecondary, size = 16.dp)
            }
            AnimatedVisibility(traceOpen) {
                Column(Modifier.fillMaxWidth().background(colors.tile).padding(16.dp)) {
                    crash.stackTrace.forEach { TwText(it, style = Tracewell.type.mono, color = colors.content) }
                }
            }
        }
    }
}

@Composable
private fun ActionButton(label: String, glyph: TwGlyph, primary: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val colors = Tracewell.colors
    val background = if (primary) colors.accent else colors.tile
    val foreground = if (primary) colors.onAccent else colors.content
    Row(
        modifier.heightIn(min = TracewellSpacing.minTouchTarget).clip(RoundedCornerShape(10.dp)).background(background)
            .pressable(onClickLabel = label, onClick = onClick).padding(horizontal = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TwIcon(glyph, foreground, size = 16.dp)
        TwText(label, style = Tracewell.type.bodyStrong, color = foreground)
    }
}

@Composable
private fun LogRow(group: LogGroup, now: Long) {
    val colors = Tracewell.colors
    val event = group.first
    val (glyph, tone) = when (event.level) {
        LogLevel.Warning -> TwGlyph.Warning to colors.warning
        LogLevel.Error, LogLevel.Fatal -> TwGlyph.Alert to colors.error
        else -> TwGlyph.Info to colors.info
    }
    Row(Modifier.fillMaxWidth().padding(12.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        TwIcon(glyph, tone, size = 22.dp)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                TwText("${event.level.word} [${event.tag}]", style = Tracewell.type.monoStrong, color = tone, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (group.count > 1) Tag("×${group.count}", style = Tracewell.type.mono)
            }
            TwText(event.message, style = Tracewell.type.mono, color = colors.content, maxLines = 6, overflow = TextOverflow.Ellipsis)
        }
        TwText(formatAgo(now - group.lastTimeMillis), style = Tracewell.type.caption, color = colors.contentSecondary)
    }
}
