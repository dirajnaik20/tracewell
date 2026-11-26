package io.github.dirajnaik20.tracewell.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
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
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.foundation.text.InlineTextContent
import androidx.compose.foundation.text.appendInlineContent
import io.github.dirajnaik20.tracewell.ui.components.TwText
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.Placeholder
import androidx.compose.ui.text.PlaceholderVerticalAlign
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.dirajnaik20.tracewell.core.CrashRecord
import io.github.dirajnaik20.tracewell.core.CrashSummarizer
import io.github.dirajnaik20.tracewell.core.AiFailure
import io.github.dirajnaik20.tracewell.core.AiPrompt
import io.github.dirajnaik20.tracewell.core.AiResult
import io.github.dirajnaik20.tracewell.core.LogCollapser
import io.github.dirajnaik20.tracewell.core.LogEvent
import io.github.dirajnaik20.tracewell.core.LogFilter
import io.github.dirajnaik20.tracewell.core.LogGroup
import io.github.dirajnaik20.tracewell.core.LogLevel
import io.github.dirajnaik20.tracewell.core.LogQuery
import io.github.dirajnaik20.tracewell.core.TagStat
import io.github.dirajnaik20.tracewell.core.tagStats
import io.github.dirajnaik20.tracewell.core.PromptBuilder
import io.github.dirajnaik20.tracewell.engine.ExplainState
import io.github.dirajnaik20.tracewell.engine.explanationKey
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
import kotlin.math.abs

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
    modelLabel: String? = null,
    explanations: Map<String, ExplainState> = emptyMap(),
    onExplainCrash: () -> Unit = {},
    onExplainLine: (LogEvent) -> Unit = {},
    onCancelExplain: (String) -> Unit = {},
    onExplainAgain: (String) -> Unit = {},
    onSaveAiKey: (String) -> Unit = {},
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
        if (crash != null) item(key = crash.explanationKey()) {
            val key = crash.explanationKey()
            Section {
                CrashCard(
                    crash, lines, now.value, onDismissCrash, modelLabel, explanations[key] ?: ExplainState.Idle,
                    onExplainCrash, { onCancelExplain(key) }, { onExplainAgain(key) }, onSaveAiKey,
                )
            }
        }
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
                        val group = rows[index]
                        val key = group.first.explanationKey()
                        LogRow(
                            group, now.value, explanations[key] ?: ExplainState.Idle,
                            { onExplainLine(group.first) }, { onCancelExplain(key) }, { onExplainAgain(key) }, onSaveAiKey,
                        )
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
private fun CrashCard(
    crash: CrashRecord,
    lines: List<LogEvent>,
    now: Long,
    onDismiss: () -> Unit,
    modelLabel: String?,
    state: ExplainState,
    onExplain: () -> Unit,
    onCancel: () -> Unit,
    onAskAgain: () -> Unit,
    onSaveKey: (String) -> Unit,
) {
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
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    TwText("Error · ${summary.headline}", style = Tracewell.type.title, color = colors.error)
                    TwText(crash.location, style = Tracewell.type.mono, color = colors.contentSecondary, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    TwText("Crashed ${formatAgo(now - crash.timeMillis)}", style = Tracewell.type.caption, color = colors.contentSecondary)
                }
                Box(
                    Modifier.heightIn(min = TracewellSpacing.minTouchTarget).pressable(onClickLabel = "Dismiss crash", onClick = onDismiss),
                    contentAlignment = Alignment.CenterEnd,
                ) { TwText("Dismiss", style = Tracewell.type.captionStrong, color = colors.error) }
            }
            CrashExplanation(
                modelLabel, state, now, copied, onExplain, onCancel, onAskAgain, onSaveKey,
                onCopyPrompt = {
                    val earlier = lines.filter { it.timeMillis <= crash.timeMillis }.takeLast(PromptBuilder.CONTEXT_LINES)
                    clipboard.setText(AnnotatedString(AiPrompt.forCrash(crash, summary, earlier)))
                    copied = true
                },
            )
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
internal fun ActionButton(label: String, glyph: TwGlyph?, primary: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val colors = Tracewell.colors
    val background = if (primary) colors.accent else colors.tile
    val foreground = if (primary) colors.onAccent else colors.content
    Row(
        modifier.heightIn(min = TracewellSpacing.minTouchTarget).clip(RoundedCornerShape(10.dp)).background(background)
            .pressable(onClickLabel = label, onClick = onClick).padding(horizontal = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        glyph?.let { TwIcon(it, foreground, size = 16.dp) }
        TwText(label, style = Tracewell.type.bodyStrong, color = foreground)
    }
}

@Composable
private fun LogRow(
    group: LogGroup,
    now: Long,
    state: ExplainState,
    onExplain: () -> Unit,
    onCancel: () -> Unit,
    onTryAgain: () -> Unit,
    onSaveKey: (String) -> Unit,
) {
    val colors = Tracewell.colors
    val event = group.first
    val (glyph, tone) = when (event.level) {
        LogLevel.Warning -> TwGlyph.Warning to colors.warning
        LogLevel.Error, LogLevel.Fatal -> TwGlyph.Alert to colors.error
        else -> TwGlyph.Info to colors.info
    }
    val explainable = event.level == LogLevel.Error || event.level == LogLevel.Fatal
    Column(Modifier.fillMaxWidth().padding(12.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            TwIcon(glyph, tone, size = 22.dp)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    TwText("${event.level.word} [${event.tag}]", style = Tracewell.type.monoStrong, color = tone, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    if (group.count > 1) Tag("×${group.count}", style = Tracewell.type.mono)
                }
                TwText(event.message, style = Tracewell.type.mono, color = colors.content, maxLines = 3, overflow = TextOverflow.Ellipsis)
            }
            TwText(formatAgo(now - group.lastTimeMillis), style = Tracewell.type.caption, color = colors.contentSecondary)
        }
        if (explainable) {
            ExplanationLink("Explain", onExplain, Modifier.align(Alignment.End), TwGlyph.Sparkle)
            val reduceMotion = Tracewell.accessibility.reduceMotion
            if (reduceMotion) {
                if (state != ExplainState.Idle) LogExplanation(state, onCancel, onTryAgain, onSaveKey)
            } else {
                AnimatedVisibility(state != ExplainState.Idle) {
                    LogExplanation(state, onCancel, onTryAgain, onSaveKey)
                }
            }
        }
    }
}


@Composable
private fun CrashExplanation(
    modelLabel: String?,
    state: ExplainState,
    now: Long,
    copied: Boolean,
    onExplain: () -> Unit,
    onCancel: () -> Unit,
    onAskAgain: () -> Unit,
    onSaveKey: (String) -> Unit,
    onCopyPrompt: () -> Unit,
) {
    val colors = Tracewell.colors
    val clipboard = LocalClipboardManager.current
    val needsSetup = (state == ExplainState.Idle && modelLabel == null) ||
        (state is ExplainState.Failed && state.reason == AiFailure.NotConfigured)
    val keyRefused = state is ExplainState.Failed && state.reason == AiFailure.KeyRefused
    val copyLabel = if (copied) "Copied" else "Copy for AI"

    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TwIcon(TwGlyph.Sparkle, colors.accent, size = 16.dp)
            TwText("AI Explanation", Modifier.weight(1f), style = Tracewell.type.bodyStrong)
            modelLabel?.let { Tag(it) }
        }
        when {
            needsSetup || keyRefused -> {
                AiKeySetup(keyRefused, onSaveKey)
                ActionButton(copyLabel, TwGlyph.Copy, false, Modifier.fillMaxWidth(), onCopyPrompt)
            }
            state == ExplainState.Idle -> {
                TwText(
                    "Sends the error, stack trace and last 50 log lines. Tokens, emails and passwords are masked first.",
                    style = Tracewell.type.caption, color = colors.contentSecondary,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    ActionButton("Explain with AI", TwGlyph.Sparkle, true, Modifier.weight(1f), onExplain)
                    ActionButton(copyLabel, TwGlyph.Copy, false, Modifier.weight(1f), onCopyPrompt)
                }
            }
            state == ExplainState.Thinking -> {
                ExplanationThinking("Reading the stack trace…", onCancel)
                ActionButton(copyLabel, TwGlyph.Copy, false, Modifier.fillMaxWidth(), onCopyPrompt)
            }
            state is ExplainState.Done -> {
                CrashAnswer(state.answer, now - state.atMillis, onAskAgain) {
                    clipboard.setText(AnnotatedString(state.answer.plainText()))
                }
                ActionButton(copyLabel, TwGlyph.Copy, false, Modifier.fillMaxWidth(), onCopyPrompt)
            }
            state is ExplainState.Failed -> {
                ExplanationFailure(state, crash = true, onTryAgain = onAskAgain)
                ActionButton(copyLabel, TwGlyph.Copy, false, Modifier.fillMaxWidth(), onCopyPrompt)
            }
        }
    }
}

/** Paste a key once on this phone; it is kept in the app's private storage, not in the build. */
@Composable
private fun AiKeySetup(refused: Boolean, onSave: (String) -> Unit) {
    val colors = Tracewell.colors
    // Plain remember: a half-typed key must not be written into saved instance state.
    var key by remember { mutableStateOf("") }
    val save = { if (key.isNotBlank()) onSave(key) }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (refused) {
            ExplanationMessage(TwGlyph.Warning, colors.warning, "The AI key was refused. Paste a new one.")
        } else {
            ExplanationMessage(TwGlyph.Info, colors.info, "Add an AI key to explain crashes here.")
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.weight(1f).heightIn(min = TracewellSpacing.minTouchTarget).clip(RoundedCornerShape(10.dp))
                    .background(colors.tile).padding(horizontal = 12.dp),
                contentAlignment = Alignment.CenterStart,
            ) {
                if (key.isEmpty()) TwText("Paste API key", style = Tracewell.type.body, color = colors.contentSecondary)
                BasicTextField(
                    value = key, onValueChange = { key = it }, singleLine = true,
                    textStyle = Tracewell.type.body.copy(color = colors.content),
                    cursorBrush = SolidColor(colors.accent),
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(autoCorrectEnabled = false, keyboardType = KeyboardType.Password, imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { save() }),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            ActionButton("Save", null, true, Modifier, save)
        }
        ExplanationText(
            "Saved on this phone only. Groq keys start with `gsk_`. Teams can set `TRACEWELL_AI_KEY` in local.properties instead.",
            style = Tracewell.type.caption.copy(color = colors.contentSecondary),
        )
    }
}

@Composable
private fun ExplanationLink(label: String, onClick: () -> Unit, modifier: Modifier = Modifier, glyph: TwGlyph? = null) {
    val accent = Tracewell.colors.accent
    Row(
        modifier.heightIn(min = TracewellSpacing.minTouchTarget).widthIn(min = TracewellSpacing.minTouchTarget)
            .pressable(role = Role.Button, onClickLabel = label, onClick = onClick),
        horizontalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        glyph?.let { TwIcon(it, accent, size = 16.dp) }
        TwText(label, style = Tracewell.type.captionStrong, color = accent)
    }
}

@Composable
private fun ExplanationThinking(label: String, onCancel: () -> Unit, compact: Boolean = false) {
    val colors = Tracewell.colors
    if (!compact && !Tracewell.accessibility.reduceMotion) {
        val phase by rememberInfiniteTransition(label = "Explanation placeholders").animateFloat(
            initialValue = -0.5f, targetValue = 1.5f,
            animationSpec = infiniteRepeatable(tween(durationMillis = 2_400, easing = LinearEasing)),
            label = "Highlight",
        )
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            listOf(1f, 0.9f, 0.6f).forEachIndexed { index, width ->
                val highlight = (1f - abs(phase - index * 0.25f) * 2f).coerceAtLeast(0f)
                Box(
                    Modifier.fillMaxWidth(width).height(12.dp)
                        .clip(RoundedCornerShape(TracewellSpacing.tileRadius)).background(colors.tile),
                ) {
                    Box(Modifier.matchParentSize().background(colors.tileStrong.copy(alpha = highlight)))
                }
            }
        }
    }
    Row(
        Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TwText(label, Modifier.weight(1f), style = Tracewell.type.caption, color = colors.contentSecondary)
        ExplanationLink("Cancel", onCancel)
    }
}

@Composable
private fun CrashAnswer(answer: AiResult.Answer, elapsedMillis: Long, onAskAgain: () -> Unit, onCopy: () -> Unit) {
    val colors = Tracewell.colors
    AnswerBlock("LIKELY CAUSE") { ExplanationText(answer.likelyCause) }
    if (answer.whereToLook.isNotEmpty()) {
        AnswerBlock("WHERE TO LOOK") {
            Column(
                Modifier.fillMaxWidth().background(colors.tile, RoundedCornerShape(TracewellSpacing.tileRadius))
                    .padding(12.dp),
            ) {
                answer.whereToLook.forEach { TwText(it, style = Tracewell.type.mono) }
            }
        }
    }
    if (answer.suggestedFix.isNotBlank()) {
        AnswerBlock("SUGGESTED FIX") { ExplanationText(answer.suggestedFix) }
    }
    Row(
        Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TwText(
            "Explained ${formatAgo(elapsedMillis)} · AI can be wrong, check before changing code",
            Modifier.weight(1f), style = Tracewell.type.caption, color = colors.contentSecondary,
        )
        ExplanationLink("Copy", onCopy)
        ExplanationLink("Ask again", onAskAgain)
    }
}

@Composable
private fun AnswerBlock(label: String, content: @Composable () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        TwText(label, style = Tracewell.type.sectionLabel, color = Tracewell.colors.contentSecondary)
        content()
    }
}

@Composable
private fun ExplanationMessage(glyph: TwGlyph, tone: Color, message: String) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        TwIcon(glyph, tone, size = 16.dp)
        ExplanationText(message)
    }
}

@Composable
private fun ExplanationFailure(state: ExplainState.Failed, crash: Boolean, onTryAgain: () -> Unit) {
    val colors = Tracewell.colors
    val message = when (state.reason) {
        AiFailure.NoNetwork -> if (crash) {
            "No internet connection. The crash is saved; try again when you're online."
        } else {
            "No internet connection. Try again when you're online."
        }
        AiFailure.KeyRefused -> "The AI key was refused. Check `TRACEWELL_AI_KEY` in local.properties."
        AiFailure.Busy -> "The AI service is busy. Try again in a minute."
        AiFailure.Other -> "Couldn't explain this: ${state.detail ?: "Something went wrong."}"
        AiFailure.NotConfigured -> "Put `TRACEWELL_AI_KEY` in local.properties. Debug builds only."
    }
    ExplanationMessage(TwGlyph.Warning, colors.warning, message)
    ExplanationLink("Try again", onTryAgain)
}

@Composable
private fun LogExplanation(state: ExplainState, onCancel: () -> Unit, onTryAgain: () -> Unit, onSaveKey: (String) -> Unit) {
    val colors = Tracewell.colors
    Column(
        Modifier.fillMaxWidth().padding(top = 12.dp)
            .background(colors.tile, RoundedCornerShape(TracewellSpacing.tileRadius)).padding(12.dp),
    ) {
        when (state) {
            ExplainState.Idle -> Unit
            ExplainState.Thinking -> ExplanationThinking("Reading the log line…", onCancel, compact = true)
            is ExplainState.Done -> LogAnswer(state.answer)
            is ExplainState.Failed -> if (state.reason == AiFailure.NotConfigured || state.reason == AiFailure.KeyRefused) {
                AiKeySetup(refused = state.reason == AiFailure.KeyRefused, onSave = onSaveKey)
            } else {
                ExplanationFailure(state, crash = false, onTryAgain = onTryAgain)
            }
        }
    }
}

@Composable
private fun LogAnswer(answer: AiResult.Answer) {
    var expanded by rememberSaveable(answer.likelyCause, answer.suggestedFix) { mutableStateOf(false) }
    var overflows by remember(answer) { mutableStateOf(false) }
    val text = remember(answer) {
        (listOf(answer.likelyCause) + answer.whereToLook + answer.suggestedFix)
            .filter(String::isNotBlank).joinToString("\n")
    }
    ExplanationText(text, maxLines = if (expanded) Int.MAX_VALUE else 4) { if (!expanded) overflows = it }
    if (expanded || overflows) {
        ExplanationLink(if (expanded) "Show less" else "Show more", { expanded = !expanded })
    }
}

private fun AiResult.Answer.plainText(): String = buildString {
    appendLine("Likely cause: $likelyCause")
    appendLine("Where to look:")
    whereToLook.forEach { appendLine(it) }
    append("Suggested fix: $suggestedFix")
}

private val inlineCode = Regex("`([^`\\n]+)`")

@Composable
private fun ExplanationText(
    text: String,
    style: TextStyle = Tracewell.type.body,
    maxLines: Int = Int.MAX_VALUE,
    onOverflow: (Boolean) -> Unit = {},
) {
    val matches = remember(text) { inlineCode.findAll(text).toList() }
    if (matches.isEmpty()) {
        TwText(AnnotatedString(text), style, emptyMap(), maxLines) { onOverflow(it.hasVisualOverflow) }
        return
    }

    val colors = Tracewell.colors
    val density = LocalDensity.current
    val measurer = rememberTextMeasurer()
    val codeStyle = style.copy(fontFamily = Tracewell.type.mono.fontFamily)
    BoxWithConstraints {
        val lineWidth = maxWidth
        val content = remember(matches, codeStyle, colors.tile, lineWidth, density, measurer) {
            matches.associate { match ->
                val code = match.groupValues[1]
                val measured = measurer.measure(code, style = codeStyle, softWrap = false).size
                val width = with(density) { minOf(measured.width.toDp() + 6.dp, lineWidth).toSp() }
                val height = with(density) { measured.height.toSp() }
                match.range.first.toString() to InlineTextContent(
                    Placeholder(width, height, PlaceholderVerticalAlign.TextCenter),
                ) {
                    Box(
                        Modifier.matchCodeBackground(colors.tile).padding(horizontal = 3.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        TwText(code, style = codeStyle, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
        val annotated = remember(text, matches) {
            buildAnnotatedString {
                var offset = 0
                matches.forEach { match ->
                    append(text.substring(offset, match.range.first))
                    appendInlineContent(match.range.first.toString(), match.groupValues[1])
                    offset = match.range.last + 1
                }
                append(text.substring(offset))
            }
        }
        TwText(annotated, style, content, maxLines) { onOverflow(it.hasVisualOverflow) }
    }
}

private fun Modifier.matchCodeBackground(color: Color): Modifier =
    fillMaxWidth().background(color, RoundedCornerShape(TracewellSpacing.chipRadius))
