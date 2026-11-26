package io.github.dirajnaik20.tracewell.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.dirajnaik20.tracewell.engine.NotificationControl
import io.github.dirajnaik20.tracewell.engine.formatAgo
import io.github.dirajnaik20.tracewell.engine.formatBytes
import io.github.dirajnaik20.tracewell.engine.formatCount
import io.github.dirajnaik20.tracewell.net.HttpCall
import io.github.dirajnaik20.tracewell.net.NetworkQuery
import io.github.dirajnaik20.tracewell.net.NetworkStats
import io.github.dirajnaik20.tracewell.net.StatusGroup
import io.github.dirajnaik20.tracewell.net.statusLabel
import io.github.dirajnaik20.tracewell.ui.components.CardRow
import io.github.dirajnaik20.tracewell.ui.components.GroupedCard
import io.github.dirajnaik20.tracewell.ui.components.InsetDivider
import io.github.dirajnaik20.tracewell.ui.components.Tag
import io.github.dirajnaik20.tracewell.ui.components.TwChip
import io.github.dirajnaik20.tracewell.ui.components.TwGlyph
import io.github.dirajnaik20.tracewell.ui.components.TwIcon
import io.github.dirajnaik20.tracewell.ui.components.TwSearchField
import io.github.dirajnaik20.tracewell.ui.components.TwText
import io.github.dirajnaik20.tracewell.ui.components.pressable
import io.github.dirajnaik20.tracewell.ui.theme.Tracewell
import io.github.dirajnaik20.tracewell.ui.theme.TracewellSpacing

private val Methods = listOf(null, "GET", "POST", "PUT", "PATCH", "DELETE")

private const val SETUP_SNIPPET = """debugImplementation("dev.tracewell:tracewell-okhttp:0.1.0")

// where the app builds its OkHttpClient, in debug builds only:
.addInterceptor(TracewellInterceptor())"""

/** Every API call the app makes, newest first, with a summary on top and filters. */
@Composable
fun NetworkScreen(
    calls: List<HttpCall>,
    totalSeen: Long,
    query: NetworkQuery,
    onQueryChange: ((NetworkQuery) -> NetworkQuery) -> Unit,
    interceptorActive: Boolean,
    live: Boolean,
    onOpen: (Long) -> Unit,
    onClear: () -> Unit,
    modifier: Modifier = Modifier,
    notifications: NotificationControl? = null,
) {
    val now = rememberNowMillis()
    val shown = remember(calls, query) { calls.filter(query::accepts) }
    val stats = remember(calls) { NetworkStats.of(calls) }
    val needsPrompt = notifications?.needsPrompt?.collectAsState()?.value == true

    LazyColumn(
        modifier.fillMaxWidth(),
        contentPadding = PaddingValues(horizontal = TracewellSpacing.screenEdge, vertical = 12.dp),
    ) {
        if (notifications != null && needsPrompt) {
            item(key = "notification-permission") { Block { NotificationPermissionCard(notifications) } }
        }
        item { Block { SummaryCard(stats, interceptorActive, live, notifications?.let { it::openSettings }) } }
        if (!interceptorActive) item { Block { SetupCard() } }
        item { Block { TwSearchField(query.text, "Filter by URL or body", { text -> onQueryChange { it.copy(text = text) } }) } }
        item {
            Block {
                Column {
                    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Methods.forEach { m ->
                            TwChip(m ?: "All methods", selected = query.method == m, onClick = { onQueryChange { it.copy(method = m) } }, describe = m ?: "all methods")
                        }
                    }
                    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        StatusGroup.entries.forEach { g ->
                            TwChip(
                                g.label, selected = query.status == g, onClick = { onQueryChange { it.copy(status = g) } },
                                count = if (g == StatusGroup.Failed || g == StatusGroup.ClientError || g == StatusGroup.ServerError) calls.count { g.accepts(it) }.takeIf { it > 0 } else null,
                                warning = false,
                            )
                        }
                    }
                }
            }
        }
        if (shown.isEmpty()) {
            item {
                GroupedCard {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        TwText(
                            when {
                                calls.isNotEmpty() -> "No calls match these filters."
                                interceptorActive -> "Waiting for API calls. Use the app and they appear here."
                                else -> "No calls yet."
                            },
                            style = Tracewell.type.body, color = Tracewell.colors.contentSecondary,
                        )
                        if (calls.isNotEmpty()) {
                            TwText(
                                "Reset filters", Modifier.heightIn(min = TracewellSpacing.minTouchTarget).pressable(onClickLabel = "Reset filters") { onQueryChange { NetworkQuery() } },
                                style = Tracewell.type.bodyStrong, color = Tracewell.colors.accent,
                            )
                        }
                    }
                }
            }
        } else {
            items(shown.size, key = { shown[it].id }, contentType = { "call" }) { index ->
                CardRow(index, shown.size) {
                    Column {
                        if (index > 0) InsetDivider(startInset = 12.dp)
                        CallRow(shown[index], now.value) { onOpen(shown[index].id) }
                    }
                }
            }
            item {
                Row(
                    Modifier.fillMaxWidth().padding(top = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically,
                ) {
                    TwText(
                        "Showing newest ${formatCount(shown.size.toLong())} of ${formatCount(maxOf(totalSeen, shown.size.toLong()))} calls",
                        Modifier.weight(1f), style = Tracewell.type.caption, color = Tracewell.colors.contentSecondary,
                    )
                    Box(Modifier.heightIn(min = TracewellSpacing.minTouchTarget).pressable(onClickLabel = "Clear all calls", onClick = onClear), contentAlignment = Alignment.CenterEnd) {
                        TwText("Clear", style = Tracewell.type.captionStrong, color = Tracewell.colors.accent)
                    }
                }
            }
        }
    }
}

/** Space below a block, in place of list spacing, so the call rows can sit flush against each other. */
@Composable
private fun Block(content: @Composable () -> Unit) {
    Box(Modifier.padding(bottom = 12.dp)) { content() }
}

@Composable
private fun SummaryCard(stats: NetworkStats, active: Boolean, live: Boolean, openNotifications: (() -> Unit)?) {
    val colors = Tracewell.colors
    GroupedCard {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                TwText(
                    when {
                        !active -> "Not set up"
                        live -> "Capturing"
                        else -> "Paused"
                    },
                    Modifier.weight(1f), style = Tracewell.type.bodyStrong,
                    color = if (active && live) colors.accent else colors.contentSecondary,
                )
                if (openNotifications != null) {
                    Box(
                        Modifier.defaultMinSize(
                            minWidth = TracewellSpacing.minTouchTarget,
                            minHeight = TracewellSpacing.minTouchTarget,
                        ).pressable(onClickLabel = "Open notification settings", onClick = openNotifications),
                        contentAlignment = Alignment.CenterEnd,
                    ) {
                        TwText("Notifications", style = Tracewell.type.captionStrong, color = colors.accent)
                    }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                StatTile("Total calls", formatCount(stats.total.toLong()), "reqs", Modifier.weight(1f))
                val failedText = if (stats.failed == 0) "0" else "${stats.failed}"
                StatTile(
                    "Failed", failedText, if (stats.failed > 0) "(${percent(stats.failedPercent)})" else "", Modifier.weight(1f),
                    problem = stats.failed > 0,
                )
                StatTile("Avg latency", stats.averageMillis?.let { formatCount(it) } ?: "-", "ms", Modifier.weight(1f))
            }
            if (stats.recentDurations.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        TwText("Latency, last ${stats.recentDurations.size} calls", style = Tracewell.type.caption, color = colors.contentSecondary)
                        stats.p95Millis?.let { TwText("p95 ${formatCount(it)} ms", style = Tracewell.type.mono, color = colors.contentSecondary) }
                    }
                    LatencyBars(stats.recentDurations)
                }
            }
        }
    }
}

private fun percent(value: Double): String = "${(value * 10).toInt() / 10.0}%"

@Composable
private fun StatTile(label: String, value: String, unit: String, modifier: Modifier, problem: Boolean = false) {
    val colors = Tracewell.colors
    Column(
        modifier.background(if (problem) colors.errorContainer else colors.tile, RoundedCornerShape(10.dp)).padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
            TwText(label, style = Tracewell.type.caption, color = if (problem) colors.error else colors.contentSecondary, maxLines = 1)
            if (problem) TwIcon(TwGlyph.Alert, colors.error, size = 12.dp, description = "has failures")
        }
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.Bottom) {
            TwText(value, style = Tracewell.type.title, color = if (problem) colors.error else colors.content, maxLines = 1)
            if (unit.isNotEmpty()) TwText(unit, style = Tracewell.type.caption, color = colors.contentSecondary, maxLines = 1)
        }
    }
}

/** One bar per recent call, oldest on the left. Failed calls are red. */
@Composable
private fun LatencyBars(durations: List<Pair<Long, Boolean>>) {
    val colors = Tracewell.colors
    val max = (durations.maxOfOrNull { it.first } ?: 1L).coerceAtLeast(1L)
    Canvas(Modifier.fillMaxWidth().height(40.dp)) {
        val gap = 3.dp.toPx()
        val barWidth = ((size.width - gap * (durations.size - 1)) / durations.size).coerceAtLeast(1f)
        durations.forEachIndexed { i, (ms, failed) ->
            val h = (size.height * ms / max).coerceAtLeast(3.dp.toPx())
            drawRoundRect(
                color = if (failed) colors.error else colors.accent,
                topLeft = Offset(i * (barWidth + gap), size.height - h),
                size = Size(barWidth, h),
                cornerRadius = CornerRadius(2.dp.toPx()),
            )
        }
    }
}

@Composable
private fun NotificationPermissionCard(control: NotificationControl) {
    val colors = Tracewell.colors
    GroupedCard {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                TwIcon(TwGlyph.Network, colors.accent, size = 20.dp)
                TwText(
                    "See API calls without opening Tracewell",
                    style = Tracewell.type.bodyStrong,
                    color = colors.content,
                )
            }
            TwText(
                "Tracewell can keep a quiet notification with your latest calls and failures. Debug builds only.",
                style = Tracewell.type.body,
                color = colors.contentSecondary,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ActionButton("Turn on", null, true, Modifier.weight(1f), control::request)
                ActionButton("Not now", null, false, Modifier.weight(1f), control::dismissPrompt)
            }
        }
    }
}

/** Shown until a Tracewell interceptor has been created, so it is clear why the list is empty. */
@Composable
private fun SetupCard() {
    val colors = Tracewell.colors
    val clipboard = LocalClipboardManager.current
    var copied by remember { mutableStateOf(false) }
    GroupedCard {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            TwText("Tracewell needs one line to see your API calls", style = Tracewell.type.bodyStrong, color = colors.content)
            TwText(
                "Add the interceptor where your app builds its OkHttpClient, in debug builds only. Nothing else changes.",
                style = Tracewell.type.body, color = colors.contentSecondary,
            )
            Box(Modifier.fillMaxWidth().background(colors.tile, RoundedCornerShape(8.dp)).padding(10.dp)) {
                TwText(SETUP_SNIPPET, style = Tracewell.type.mono, color = colors.content)
            }
            Box(
                Modifier.heightIn(min = TracewellSpacing.minTouchTarget)
                    .pressable(onClickLabel = "Copy setup code") { clipboard.setText(AnnotatedString(SETUP_SNIPPET)); copied = true },
                contentAlignment = Alignment.CenterStart,
            ) { TwText(if (copied) "Copied" else "Copy", style = Tracewell.type.bodyStrong, color = colors.accent) }
        }
    }
}

/** Two lines: what was called and when, then where, how it went, how long and how big. */
@Composable
private fun CallRow(call: HttpCall, now: Long, onClick: () -> Unit) {
    val colors = Tracewell.colors
    Column(
        Modifier.fillMaxWidth()
            .background(if (call.isFailure) colors.errorContainer else colors.surface)
            .pressable(onClickLabel = "Open ${call.method} ${call.path}", onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            MethodBadge(call.method)
            TwText(call.path, Modifier.weight(1f), style = Tracewell.type.monoStrong, color = colors.content, maxLines = 1, overflow = TextOverflow.Ellipsis)
            TwText(formatAgo(now - call.startMillis), style = Tracewell.type.caption, color = colors.contentSecondary, maxLines = 1)
            TwIcon(TwGlyph.Chevron, colors.contentSecondary, size = 12.dp)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            StatusChip(call)
            TwText(
                buildString {
                    call.durationMillis?.let { append(formatCount(it)).append(" ms") }
                    call.responseBody?.takeIf { it.sizeBytes >= 0 }?.let { if (isNotEmpty()) append(" · "); append(formatBytes(it.sizeBytes)) }
                    if (isEmpty()) append(if (call.isPending) "waiting" else "")
                },
                style = Tracewell.type.mono, color = colors.contentSecondary, maxLines = 1,
            )
            TwText(call.host, Modifier.weight(1f), style = Tracewell.type.caption, color = colors.contentSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
internal fun MethodBadge(method: String) {
    val colors = Tracewell.colors
    Box(Modifier.background(colors.tile, RoundedCornerShape(4.dp)).padding(horizontal = 6.dp, vertical = 2.dp)) {
        TwText(method, style = Tracewell.type.monoStrong, color = colors.contentSecondary, maxLines = 1)
    }
}

/** Icon and words together, so the result never depends on colour alone. */
@Composable
internal fun StatusChip(call: HttpCall) {
    val colors = Tracewell.colors
    val (background, foreground, glyph) = when {
        call.isPending -> Triple(colors.tile, colors.contentSecondary, TwGlyph.Clock)
        call.isFailure -> Triple(colors.errorContainer, colors.error, if (call.statusCode == null) TwGlyph.Alert else TwGlyph.Warning)
        else -> Triple(colors.accentContainer, colors.accent, TwGlyph.Check)
    }
    Row(
        Modifier.background(background, RoundedCornerShape(6.dp)).padding(horizontal = 8.dp, vertical = 3.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically,
    ) {
        TwIcon(glyph, foreground, size = 12.dp)
        TwText(if (call.isPending) "Pending…" else call.statusLabel(), style = Tracewell.type.monoStrong, color = foreground, maxLines = 1)
    }
}
