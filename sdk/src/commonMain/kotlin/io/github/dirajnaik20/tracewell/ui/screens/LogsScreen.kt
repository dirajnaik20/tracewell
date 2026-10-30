package io.github.dirajnaik20.tracewell.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import io.github.dirajnaik20.tracewell.ui.components.TwText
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
import io.github.dirajnaik20.tracewell.core.PromptBuilder
import io.github.dirajnaik20.tracewell.engine.formatAgo
import io.github.dirajnaik20.tracewell.engine.formatCount
import io.github.dirajnaik20.tracewell.ui.components.CardRow
import io.github.dirajnaik20.tracewell.ui.components.GroupedCard
import io.github.dirajnaik20.tracewell.ui.components.InsetDivider
import io.github.dirajnaik20.tracewell.ui.components.LiveDot
import io.github.dirajnaik20.tracewell.ui.components.Tag
import io.github.dirajnaik20.tracewell.ui.components.TwGlyph
import io.github.dirajnaik20.tracewell.ui.components.TwIcon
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
    streaming: Boolean,
    onClear: () -> Unit,
    onDismissCrash: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = Tracewell.colors
    val now = rememberNowMillis()
    var query by remember { mutableStateOf("") }
    var filter by remember { mutableStateOf(LogFilter.ErrorsAndWarnings) }
    val rows = remember(lines, filter, query) {
        val matching = lines.filter { filter.accepts(it.level) }
            .filter { query.isBlank() || it.tag.contains(query, true) || it.message.contains(query, true) }
        LogCollapser.collapse(matching).asReversed().take(MAX_ROWS)
    }
    val rowKeys = remember(rows) {
        uniqueKeys(rows.map { "${it.first.timeMillis}|${it.first.thread}|${it.first.tag}|${it.first.message.hashCode()}" })
    }

    LazyColumn(
        modifier.fillMaxWidth(),
        contentPadding = PaddingValues(horizontal = TracewellSpacing.screenEdge, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        item { SearchField(query) { query = it } }
        item { FilterControl(filter) { filter = it } }
        item {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (streaming) {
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
            }
        }
        captureError?.let { message ->
            item { TwText("Log capture stopped: $message", style = Tracewell.type.mono, color = colors.error) }
        }
        if (crash != null) item { CrashCard(crash, lines, now.value, onDismissCrash) }
        item {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    TwText("Structured Stream", style = Tracewell.type.title, color = colors.content)
                    Tag(formatCount(rows.size.toLong()), background = colors.accentContainer, foreground = colors.accent)
                }
                Box(
                    Modifier.heightIn(min = TracewellSpacing.minTouchTarget).pressable(onClickLabel = "Clear log lines", onClick = onClear),
                    contentAlignment = Alignment.CenterEnd,
                ) { TwText("Clear", style = Tracewell.type.captionStrong, color = colors.accent) }
            }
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
            // Rows sit directly against each other, so the 16dp gap above is pulled back out.
            items(rows.size, key = { rowKeys[it] }, contentType = { "log-row" }) { index ->
                CardRow(index, rows.size, Modifier.offset(y = if (index == 0) 0.dp else (-16).dp)) {
                    Column {
                        if (index > 0) InsetDivider(startInset = 12.dp)
                        LogRow(rows[index], now.value)
                    }
                }
            }
        }
    }
}

@Composable
private fun SearchField(query: String, onChange: (String) -> Unit) {
    val colors = Tracewell.colors
    Row(
        Modifier.fillMaxWidth().heightIn(min = TracewellSpacing.minTouchTarget).clip(RoundedCornerShape(10.dp))
            .background(colors.tile).padding(horizontal = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TwIcon(TwGlyph.Search, colors.contentSecondary, size = 16.dp)
        Box(Modifier.weight(1f)) {
            if (query.isEmpty()) TwText("Filter logs or tags...", style = Tracewell.type.body, color = colors.contentSecondary)
            BasicTextField(
                value = query, onValueChange = onChange, singleLine = true,
                textStyle = Tracewell.type.body.copy(color = colors.content),
                cursorBrush = SolidColor(colors.accent),
                modifier = Modifier.fillMaxWidth(),
            )
        }
        TwIcon(TwGlyph.Mic, colors.contentSecondary, size = 16.dp, description = "Dictate")
    }
}

@Composable
private fun FilterControl(selected: LogFilter, onSelect: (LogFilter) -> Unit) {
    val colors = Tracewell.colors
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(colors.tile).padding(2.dp)) {
        LogFilter.entries.forEach { option ->
            val isSelected = option == selected
            Box(
                Modifier.weight(1f).heightIn(min = TracewellSpacing.minTouchTarget).clip(RoundedCornerShape(8.dp))
                    .background(if (isSelected) colors.tileStrong else colors.tile)
                    .semantics { this.selected = isSelected }
                    .pressable(role = Role.Tab, onClickLabel = option.label) { onSelect(option) }
                    .padding(horizontal = 8.dp),
                contentAlignment = Alignment.Center,
            ) {
                TwText(option.label, style = Tracewell.type.captionStrong, color = colors.content)
            }
        }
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
                    ActionButton("Explain", TwGlyph.Sparkle, primary = false, modifier = Modifier.weight(1f)) {}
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
