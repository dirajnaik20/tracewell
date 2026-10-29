package io.github.dirajnaik20.tracewell.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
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
import androidx.compose.ui.unit.dp
import io.github.dirajnaik20.tracewell.core.CrashSummarizer
import io.github.dirajnaik20.tracewell.core.LogFilter
import io.github.dirajnaik20.tracewell.core.LogLevel
import io.github.dirajnaik20.tracewell.core.PromptBuilder
import io.github.dirajnaik20.tracewell.sample.LogRowSample
import io.github.dirajnaik20.tracewell.sample.SampleData
import io.github.dirajnaik20.tracewell.ui.components.GroupedCard
import io.github.dirajnaik20.tracewell.ui.components.InsetDivider
import io.github.dirajnaik20.tracewell.ui.components.LiveDot
import io.github.dirajnaik20.tracewell.ui.components.Tag
import io.github.dirajnaik20.tracewell.ui.components.TwGlyph
import io.github.dirajnaik20.tracewell.ui.components.TwIcon
import io.github.dirajnaik20.tracewell.ui.components.pressable
import io.github.dirajnaik20.tracewell.ui.theme.Tracewell
import io.github.dirajnaik20.tracewell.ui.theme.TracewellSpacing

@Composable
fun LogsScreen(modifier: Modifier = Modifier) {
    val colors = Tracewell.colors
    var query by remember { mutableStateOf("") }
    var filter by remember { mutableStateOf(LogFilter.ErrorsAndWarnings) }
    val rows = SampleData.logs.filter { filter.accepts(it.event.level) }
        .filter { query.isBlank() || it.event.tag.contains(query, true) || it.event.message.contains(query, true) }

    Column(
        modifier.fillMaxWidth().verticalScroll(rememberScrollState())
            .padding(horizontal = TracewellSpacing.screenEdge, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        SearchField(query) { query = it }
        FilterControl(filter) { filter = it }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                LiveDot(colors.accent, 4.dp)
                Text("LIVE TAIL STREAM", style = Tracewell.type.sectionLabel, color = colors.accent)
            }
            Text("Buffer: 4,096 ops", style = Tracewell.type.mono, color = colors.contentSecondary)
        }
        CrashCard()
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("Structured Stream", style = Tracewell.type.title, color = colors.content)
                Tag("3 NEW", background = colors.accentContainer, foreground = colors.accent)
            }
            Text("Auto-scroll", style = Tracewell.type.captionStrong, color = colors.accent)
        }
        GroupedCard {
            Column {
                rows.forEachIndexed { index, row ->
                    if (index > 0) InsetDivider(startInset = 12.dp)
                    LogRow(row)
                }
                if (rows.isEmpty()) {
                    Text("No log lines match.", Modifier.padding(16.dp), style = Tracewell.type.body, color = colors.contentSecondary)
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
            if (query.isEmpty()) Text("Filter logs or tags...", style = Tracewell.type.body, color = colors.contentSecondary)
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
                Text(option.label, style = Tracewell.type.captionStrong, color = colors.content)
            }
        }
    }
}

@Composable
private fun CrashCard() {
    val colors = Tracewell.colors
    val crash = SampleData.crash
    val summary = remember { CrashSummarizer.summarize(crash) }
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
                    Text("Error · ${summary.headline}", style = Tracewell.type.title, color = colors.error)
                    Text(crash.location, style = Tracewell.type.mono, color = colors.contentSecondary)
                }
                Tag("12s ago", background = colors.errorContainer, foreground = colors.error)
            }
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    TwIcon(TwGlyph.Bulb, colors.accent, size = 16.dp)
                    Text("Plain-English Diagnostic", style = Tracewell.type.bodyStrong, color = colors.content)
                }
                Text(summary.whatHappened, style = Tracewell.type.body, color = colors.content)
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    ActionButton(
                        if (copied) "Copied" else "Copy for AI", TwGlyph.Copy, primary = true, modifier = Modifier.weight(1f),
                    ) {
                        clipboard.setText(AnnotatedString(PromptBuilder.build(crash, summary, SampleData.logs.map { it.event })))
                        copied = true
                    }
                    ActionButton("Explain", TwGlyph.Sparkle, primary = false, modifier = Modifier.weight(1f)) {}
                }
                Text(
                    "Prompts formatted with active schema & context snapshot",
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
                Text("Full Stack Trace (${crash.stackTrace.size} lines)", style = Tracewell.type.bodyStrong, color = colors.content)
                TwIcon(TwGlyph.ChevronDown, colors.contentSecondary, size = 16.dp)
            }
            AnimatedVisibility(traceOpen) {
                Column(Modifier.fillMaxWidth().background(colors.tile).padding(16.dp)) {
                    crash.stackTrace.forEach { Text(it, style = Tracewell.type.mono, color = colors.content) }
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
        Text(label, style = Tracewell.type.bodyStrong, color = foreground)
    }
}

@Composable
private fun LogRow(row: LogRowSample) {
    val colors = Tracewell.colors
    val level = row.event.level
    val (glyph, tone) = when (level) {
        LogLevel.Warning -> TwGlyph.Warning to colors.warning
        LogLevel.Error, LogLevel.Fatal -> TwGlyph.Alert to colors.error
        else -> TwGlyph.Info to colors.info
    }
    Row(Modifier.fillMaxWidth().padding(12.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        TwIcon(glyph, tone, size = 22.dp)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("${level.word} [${row.event.tag}]", style = Tracewell.type.monoStrong, color = tone)
                if (row.repeats > 1) Tag("×${row.repeats}", style = Tracewell.type.mono)
            }
            Text(row.event.message, style = Tracewell.type.mono, color = colors.content)
        }
        Text(row.ago, style = Tracewell.type.caption, color = colors.contentSecondary)
    }
}
