package io.github.dirajnaik20.tracewell.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import io.github.dirajnaik20.tracewell.core.LogEvent
import io.github.dirajnaik20.tracewell.engine.DbChange
import io.github.dirajnaik20.tracewell.engine.formatAgo
import io.github.dirajnaik20.tracewell.engine.formatBytes
import io.github.dirajnaik20.tracewell.engine.formatCount
import io.github.dirajnaik20.tracewell.net.HttpBody
import io.github.dirajnaik20.tracewell.net.HttpCall
import io.github.dirajnaik20.tracewell.net.HttpHeader
import io.github.dirajnaik20.tracewell.net.JsonRow
import io.github.dirajnaik20.tracewell.net.aroundCall
import io.github.dirajnaik20.tracewell.net.explanation
import io.github.dirajnaik20.tracewell.net.flattenJson
import io.github.dirajnaik20.tracewell.net.isSensitiveHeader
import io.github.dirajnaik20.tracewell.net.parseJson
import io.github.dirajnaik20.tracewell.net.prettyJson
import io.github.dirajnaik20.tracewell.net.toCurl
import io.github.dirajnaik20.tracewell.net.toPrompt
import io.github.dirajnaik20.tracewell.ui.components.CardRow
import io.github.dirajnaik20.tracewell.ui.components.GroupedCard
import io.github.dirajnaik20.tracewell.ui.components.InsetDivider
import io.github.dirajnaik20.tracewell.ui.components.Tag
import io.github.dirajnaik20.tracewell.ui.components.TwGlyph
import io.github.dirajnaik20.tracewell.ui.components.TwIcon
import io.github.dirajnaik20.tracewell.ui.components.TwSearchField
import io.github.dirajnaik20.tracewell.ui.components.TwSegmented
import io.github.dirajnaik20.tracewell.ui.components.TwText
import io.github.dirajnaik20.tracewell.ui.components.pressable
import io.github.dirajnaik20.tracewell.ui.theme.Tracewell
import io.github.dirajnaik20.tracewell.ui.theme.TracewellSpacing

private enum class Part(val label: String) { Request("Request"), Response("Response") }
private enum class BodyView(val label: String) { Tree("Tree"), Raw("Raw") }

/** Rows of a body drawn at once; "Show more" adds this many. A big body would otherwise freeze the screen. */
private const val ROW_STEP = 300

@Composable
fun CallDetailScreen(
    call: HttpCall,
    logs: List<LogEvent>,
    changes: List<DbChange>,
    modifier: Modifier = Modifier,
) {
    val now = rememberNowMillis()
    val clipboard = LocalClipboardManager.current
    var part by remember(call.id) { mutableStateOf(if (call.statusCode != null) Part.Response else Part.Request) }
    var reveal by remember(call.id) { mutableStateOf(false) }
    var copied by remember(call.id) { mutableStateOf<String?>(null) }
    val around = remember(call, logs, changes) { aroundCall(call, logs, changes) }

    Column(modifier.fillMaxSize()) {
        LazyColumn(
            Modifier.weight(1f).fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = TracewellSpacing.screenEdge, vertical = 12.dp),
        ) {
            item { Gap { HeaderCard(call, now.value) { clipboard.setText(AnnotatedString(call.url)); copied = "url" } } }
            item { Gap { TwSegmented(Part.entries, part, { it.label }, { part = it }) } }
            val headers = if (part == Part.Request) call.requestHeaders else call.responseHeaders
            val body = if (part == Part.Request) call.requestBody else call.responseBody
            item {
                Gap {
                    HeadersCard(
                        title = if (part == Part.Request) "Request headers" else "Response headers",
                        headers = headers, reveal = reveal, onReveal = { reveal = !reveal },
                        onCopyAll = { clipboard.setText(AnnotatedString(headers.joinToString("\n") { "${it.name}: ${it.value}" })) },
                        pending = part == Part.Response && call.isPending,
                    )
                }
            }
            bodySection(call.id, part.name, body)
            item { Gap { AroundCard(around.logs, around.changes, call.startMillis) } }
        }
        ActionBar(
            copied = copied,
            onCurl = { clipboard.setText(AnnotatedString(call.toCurl())); copied = "curl" },
            onAi = { clipboard.setText(AnnotatedString(call.toPrompt(around.logs, around.changes))); copied = "ai" },
        )
    }
}

/** OkHttp says "h2"; people say "HTTP/2". */
private fun protocolLabel(protocol: String): String = when (protocol.lowercase()) {
    "h2", "h2_prior_knowledge" -> "HTTP/2"
    "h3" -> "HTTP/3"
    "http/1.1" -> "HTTP/1.1"
    "http/1.0" -> "HTTP/1.0"
    else -> protocol.uppercase()
}

@Composable
private fun Gap(content: @Composable () -> Unit) {
    Box(Modifier.padding(bottom = 12.dp)) { content() }
}

@Composable
private fun HeaderCard(call: HttpCall, now: Long, onCopyUrl: () -> Unit) {
    val colors = Tracewell.colors
    GroupedCard {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.Top) {
                MethodBadge(call.method)
                TwText(call.url, Modifier.weight(1f), style = Tracewell.type.mono, color = colors.content)
                Box(
                    Modifier.heightIn(min = TracewellSpacing.minTouchTarget).width(TracewellSpacing.minTouchTarget).pressable(onClickLabel = "Copy URL", onClick = onCopyUrl),
                    contentAlignment = Alignment.Center,
                ) { TwIcon(TwGlyph.Copy, colors.contentSecondary, size = 18.dp, description = "Copy URL") }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                StatusChip(call)
                call.protocol?.let { Tag(protocolLabel(it), background = colors.tile, foreground = colors.contentSecondary, style = Tracewell.type.mono) }
            }
            TwText(
                buildList {
                    call.durationMillis?.let { add("${formatCount(it)} ms") }
                    call.responseBody?.takeIf { it.sizeBytes >= 0 }?.let { add(formatBytes(it.sizeBytes)) }
                    add(formatAgo(now - call.startMillis))
                }.joinToString(" · "),
                style = Tracewell.type.mono, color = colors.contentSecondary,
            )
            call.explanation()?.let { why ->
                Row(
                    Modifier.fillMaxWidth().background(if (call.isFailure) colors.errorContainer else colors.tile, RoundedCornerShape(10.dp)).padding(12.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    TwIcon(TwGlyph.Alert, colors.error, size = 20.dp)
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        TwText(why.headline, style = Tracewell.type.bodyStrong, color = colors.content)
                        TwText(why.detail, style = Tracewell.type.body, color = colors.contentSecondary)
                    }
                }
            }
        }
    }
}

@Composable
private fun HeadersCard(title: String, headers: List<HttpHeader>, reveal: Boolean, onReveal: () -> Unit, onCopyAll: () -> Unit, pending: Boolean) {
    val colors = Tracewell.colors
    val hasSecrets = headers.any { isSensitiveHeader(it.name) }
    GroupedCard {
        Column(Modifier.padding(12.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                TwText("${title.uppercase()} (${headers.size})", style = Tracewell.type.sectionLabel, color = colors.contentSecondary)
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    if (hasSecrets) LinkButton(if (reveal) "Hide secrets" else "Reveal secrets", onReveal)
                    if (headers.isNotEmpty()) LinkButton("Copy all", onCopyAll)
                }
            }
            when {
                pending -> TwText("Waiting for the response…", Modifier.padding(vertical = 8.dp), style = Tracewell.type.body, color = colors.contentSecondary)
                headers.isEmpty() -> TwText("No headers.", Modifier.padding(vertical = 8.dp), style = Tracewell.type.body, color = colors.contentSecondary)
                else -> headers.forEach { h ->
                    val masked = isSensitiveHeader(h.name) && !reveal
                    Column(Modifier.padding(vertical = 6.dp)) {
                        TwText(h.name, style = Tracewell.type.monoStrong, color = colors.accent)
                        TwText(if (masked) "••••••••••••  (masked)" else h.value, style = Tracewell.type.mono, color = colors.content)
                    }
                }
            }
        }
    }
}

@Composable
private fun LinkButton(label: String, onClick: () -> Unit) {
    Box(
        Modifier.heightIn(min = TracewellSpacing.minTouchTarget).pressable(onClickLabel = label, onClick = onClick).padding(horizontal = 6.dp),
        contentAlignment = Alignment.Center,
    ) { TwText(label, style = Tracewell.type.captionStrong, color = Tracewell.colors.accent) }
}

/** The payload: a header card, then the body as separate rows so a long one stays fast. */
private fun androidx.compose.foundation.lazy.LazyListScope.bodySection(callId: Long, partName: String, body: HttpBody?) {
    item(key = "body-head-$partName") {
        Gap { BodyBlock(callId, partName, body) }
    }
}

@Composable
private fun BodyBlock(callId: Long, partName: String, body: HttpBody?) {
    val colors = Tracewell.colors
    val clipboard = LocalClipboardManager.current
    var view by remember(callId, partName) { mutableStateOf(BodyView.Tree) }
    var search by remember(callId, partName) { mutableStateOf("") }
    var folded by remember(callId, partName) { mutableStateOf(emptySet<String>()) }
    var limit by remember(callId, partName, view) { mutableStateOf(ROW_STEP) }
    val json = remember(body?.text) { body?.text?.let(::parseJson) }
    val treeRows = remember(json, folded) { json?.let { flattenJson(it, folded) }.orEmpty() }
    val rawLines = remember(json, body?.text) { (json?.let(::prettyJson) ?: body?.text.orEmpty()).lines() }
    val showTree = json != null && view == BodyView.Tree

    GroupedCard {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    TwText("Payload body", style = Tracewell.type.bodyStrong, color = colors.content)
                    if (body != null) Tag(
                        listOfNotNull(if (json != null) "JSON" else body.contentType?.substringBefore(';'), if (body.sizeBytes >= 0) formatBytes(body.sizeBytes) else null).joinToString(" · "),
                        background = colors.tile, foreground = colors.contentSecondary, style = Tracewell.type.mono,
                    )
                }
                if (body?.text != null) LinkButton("Copy", { clipboard.setText(AnnotatedString(body.text)) })
            }
            when {
                body == null || (body.text != null && body.text.isEmpty() && body.sizeBytes <= 0) ->
                    TwText("No body.", style = Tracewell.type.body, color = colors.contentSecondary)
                body.text == null -> TwText(
                    if (body.sizeBytes < 0) "A stream with no end, so it is not captured." else "Binary content (${formatBytes(body.sizeBytes)}). Not shown.",
                    style = Tracewell.type.body, color = colors.contentSecondary,
                )
                else -> {
                    if (json != null) TwSegmented(BodyView.entries, view, { it.label }, { view = it })
                    TwSearchField(search, "Search in body", { search = it })
                    if (body.truncated) TwText(
                        "Showing the first ${formatBytes(body.text.length.toLong())} of ${formatBytes(body.sizeBytes)}.",
                        style = Tracewell.type.caption, color = colors.warning,
                    )
                    val lines = if (showTree) treeRows.size else rawLines.size
                    val matches = if (search.isBlank()) 0 else if (showTree) treeRows.count { rowMatches(it, search) } else rawLines.count { it.contains(search, ignoreCase = true) }
                    if (search.isNotBlank()) TwText(if (matches == 0) "No matches" else "$matches ${if (matches == 1) "match" else "matches"}", style = Tracewell.type.caption, color = colors.contentSecondary)
                    Column(Modifier.fillMaxWidth().background(colors.tile, RoundedCornerShape(8.dp)).padding(8.dp)) {
                        if (showTree) {
                            treeRows.take(limit).forEach { row ->
                                TreeRow(row, hit = search.isNotBlank() && rowMatches(row, search)) {
                                    folded = if (row.path in folded) folded - row.path else folded + row.path
                                }
                            }
                        } else {
                            rawLines.take(limit).forEach { line ->
                                val hit = search.isNotBlank() && line.contains(search, ignoreCase = true)
                                TwText(line.ifEmpty { " " }, Modifier.fillMaxWidth().background(if (hit) colors.accentContainer else colors.tile), style = Tracewell.type.mono, color = colors.content)
                            }
                        }
                        if (lines > limit) LinkButton("Show more (${formatCount((lines - limit).toLong())} lines left)") { limit += ROW_STEP }
                    }
                }
            }
        }
    }
}

private fun rowMatches(row: JsonRow, query: String) =
    row.key?.contains(query, ignoreCase = true) == true || row.text.contains(query, ignoreCase = true)

@Composable
private fun TreeRow(row: JsonRow, hit: Boolean, onFold: () -> Unit) {
    val colors = Tracewell.colors
    Row(
        Modifier.fillMaxWidth().background(if (hit) colors.accentContainer else colors.tile).padding(start = (row.depth * 14).dp),
        verticalAlignment = Alignment.Top,
    ) {
        if (row.foldable) {
            Box(
                Modifier.width(24.dp).heightIn(min = 22.dp).pressable(onClickLabel = if (row.folded) "Expand" else "Collapse", onClick = onFold),
                contentAlignment = Alignment.Center,
            ) { TwIcon(if (row.folded) TwGlyph.Chevron else TwGlyph.ChevronDown, colors.contentSecondary, size = 12.dp) }
        } else {
            Box(Modifier.width(24.dp))
        }
        row.key?.let { TwText("\"$it\": ", style = Tracewell.type.monoStrong, color = colors.accent) }
        TwText(
            row.text, Modifier.weight(1f),
            style = Tracewell.type.mono,
            color = when (row.kind) {
                JsonRow.Kind.String -> colors.content
                JsonRow.Kind.Number -> colors.info
                JsonRow.Kind.Bool, JsonRow.Kind.Null -> colors.warning
                else -> colors.contentSecondary
            },
        )
    }
}

/** What else the app was doing while this call was in flight. */
@Composable
private fun AroundCard(logs: List<LogEvent>, changes: List<DbChange>, start: Long) {
    val colors = Tracewell.colors
    var open by remember { mutableStateOf(false) }
    GroupedCard {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    TwText("Around this call", style = Tracewell.type.bodyStrong, color = colors.content)
                    TwText(
                        if (logs.isEmpty() && changes.isEmpty()) "No log lines or database changes happened during this request."
                        else "${logs.size} log ${if (logs.size == 1) "line" else "lines"} and ${changes.size} database ${if (changes.size == 1) "change" else "changes"} during this request.",
                        style = Tracewell.type.caption, color = colors.contentSecondary,
                    )
                }
                if (logs.isNotEmpty() || changes.isNotEmpty()) LinkButton(if (open) "Hide" else "Show") { open = !open }
            }
            if (open) {
                val rows = (logs.map { it.timeMillis to "${it.level.word} [${it.tag}] ${it.message}" } + changes.map { it.timeMillis to "DB: ${it.summary}" }).sortedBy { it.first }
                rows.take(40).forEachIndexed { i, (time, text) ->
                    if (i > 0) InsetDivider(startInset = 0.dp)
                    Row(Modifier.padding(vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TwText("+${time - start} ms", Modifier.width(64.dp), style = Tracewell.type.mono, color = colors.contentSecondary)
                        TwText(text, Modifier.weight(1f), style = Tracewell.type.mono, color = colors.content)
                    }
                }
            }
        }
    }
}

@Composable
private fun ActionBar(copied: String?, onCurl: () -> Unit, onAi: () -> Unit) {
    val colors = Tracewell.colors
    Row(
        Modifier.fillMaxWidth().background(colors.chrome).padding(horizontal = TracewellSpacing.screenEdge, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            Modifier.heightIn(min = TracewellSpacing.minTouchTarget).background(colors.tile, RoundedCornerShape(10.dp))
                .pressable(onClickLabel = "Copy as cURL", onClick = onCurl).padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically,
        ) {
            TwIcon(TwGlyph.Terminal, colors.content, size = 16.dp)
            TwText(if (copied == "curl") "Copied" else "cURL", style = Tracewell.type.bodyStrong, color = colors.content)
        }
        Row(
            Modifier.weight(1f).heightIn(min = TracewellSpacing.minTouchTarget).background(colors.accent, RoundedCornerShape(10.dp))
                .pressable(onClickLabel = "Copy for AI", onClick = onAi).padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally), verticalAlignment = Alignment.CenterVertically,
        ) {
            TwIcon(TwGlyph.Copy, colors.onAccent, size = 16.dp)
            TwText(if (copied == "ai") "Copied" else "Copy for AI", style = Tracewell.type.bodyStrong, color = colors.onAccent)
        }
    }
}
