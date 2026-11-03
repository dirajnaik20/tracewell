package io.github.dirajnaik20.tracewell.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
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
import io.github.dirajnaik20.tracewell.engine.formatBytes
import io.github.dirajnaik20.tracewell.engine.formatCount
import io.github.dirajnaik20.tracewell.net.HttpBody
import io.github.dirajnaik20.tracewell.net.JsonRow
import io.github.dirajnaik20.tracewell.net.JsonValue
import io.github.dirajnaik20.tracewell.net.containerPaths
import io.github.dirajnaik20.tracewell.net.decodeForm
import io.github.dirajnaik20.tracewell.net.describeJson
import io.github.dirajnaik20.tracewell.net.flattenJson
import io.github.dirajnaik20.tracewell.net.looksLikeJson
import io.github.dirajnaik20.tracewell.net.parseJson
import io.github.dirajnaik20.tracewell.net.prettyPrintLenient
import io.github.dirajnaik20.tracewell.ui.components.GroupedCard
import io.github.dirajnaik20.tracewell.ui.components.Tag
import io.github.dirajnaik20.tracewell.ui.components.TwGlyph
import io.github.dirajnaik20.tracewell.ui.components.TwIcon
import io.github.dirajnaik20.tracewell.ui.components.TwSearchField
import io.github.dirajnaik20.tracewell.ui.components.TwSegmented
import io.github.dirajnaik20.tracewell.ui.components.TwText
import io.github.dirajnaik20.tracewell.ui.components.pressable
import io.github.dirajnaik20.tracewell.ui.theme.Tracewell
import io.github.dirajnaik20.tracewell.ui.theme.TracewellSpacing

private enum class View(val label: String) { Tree("Tree"), Formatted("Formatted") }

/** Rows drawn at once; "Show more" adds this many. A very large body would otherwise freeze the screen. */
private const val ROW_STEP = 400

/** A string longer than this is cut in the tree until tapped. */
private const val LONG_STRING = 240

/** A document with more rows than this starts partly folded, so it opens readable instead of as a wall of text. */
private const val LARGE_ROWS = 120

/** At most this many search results are listed. */
private const val MAX_RESULTS = 200

/**
 * A request or response body, made readable.
 *
 * - JSON opens as a tree. Big documents start folded to a useful depth, and every folded item shows a short
 *   preview of what is inside it. Long text values are cut until tapped.
 * - JSON that was cut off at the size limit, or is slightly invalid, cannot be a tree, so it is laid out one value
 *   per line instead of as one huge line.
 * - Searching lists the matching values with where they are (for example `[12].email`), however deep they sit.
 */
@Composable
internal fun BodyViewer(callId: Long, partName: String, body: HttpBody?) {
    val colors = Tracewell.colors
    val clipboard = LocalClipboardManager.current
    val text = body?.text
    val json = remember(text) { text?.let(::parseJson) }
    val jsonLike = json != null || (text != null && looksLikeJson(text))
    val isForm = body?.contentType?.contains("x-www-form-urlencoded", ignoreCase = true) == true
    val formatted = remember(text, isForm, jsonLike) {
        when {
            text == null -> ""
            jsonLike -> prettyPrintLenient(text)
            isForm -> decodeForm(text).joinToString("\n") { (k, v) -> "$k = $v" }
            else -> text
        }
    }
    val lines = remember(formatted) { formatted.lines() }
    val startFolded = remember(json) {
        json?.let { j ->
            if (flattenJson(j, emptySet()).size > LARGE_ROWS) containerPaths(j, minDepth = if (j is JsonValue.Arr) 1 else 2) else emptySet()
        } ?: emptySet()
    }

    var view by remember(callId, partName) { mutableStateOf(View.Tree) }
    var search by remember(callId, partName) { mutableStateOf("") }
    var folded by remember(callId, partName, json) { mutableStateOf(startFolded) }
    var openStrings by remember(callId, partName) { mutableStateOf(emptySet<String>()) }
    var limit by remember(callId, partName, view) { mutableStateOf(ROW_STEP) }
    val showTree = json != null && view == View.Tree
    val searching = search.isNotBlank()

    GroupedCard {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    TwText("Payload body", style = Tracewell.type.bodyStrong, color = colors.content)
                    if (body != null) Tag(
                        listOfNotNull(
                            when { jsonLike -> "JSON"; isForm -> "Form"; else -> body.contentType?.substringBefore(';') },
                            if (body.sizeBytes >= 0) formatBytes(body.sizeBytes) else null,
                        ).joinToString(" · "),
                        background = colors.tile, foreground = colors.contentSecondary, style = Tracewell.type.mono,
                    )
                }
                if (text != null && text.isNotEmpty()) LinkButton("Copy") { clipboard.setText(AnnotatedString(if (jsonLike || isForm) formatted else text)) }
            }
            when {
                body == null || (text != null && text.isEmpty() && body.sizeBytes <= 0) ->
                    TwText("No body.", style = Tracewell.type.body, color = colors.contentSecondary)
                text == null -> TwText(
                    if (body.sizeBytes < 0) "A stream with no end, so it is not captured." else "Binary content (${formatBytes(body.sizeBytes)}). Not shown.",
                    style = Tracewell.type.body, color = colors.contentSecondary,
                )
                else -> {
                    json?.let { TwText(describeJson(it), style = Tracewell.type.caption, color = colors.contentSecondary) }
                    if (body.truncated) {
                        TwText(
                            "Cut off: showing the first ${formatBytes(text.length.toLong())} of ${formatBytes(body.sizeBytes)}." +
                                if (json == null && jsonLike) " The tree needs the whole document, so it is laid out as formatted text." else "",
                            style = Tracewell.type.caption, color = colors.warning,
                        )
                    } else if (json == null && jsonLike) {
                        TwText("This is not valid JSON, so it is shown as formatted text.", style = Tracewell.type.caption, color = colors.warning)
                    }
                    if (json != null) TwSegmented(View.entries, view, { it.label }, { view = it })
                    TwSearchField(search, "Search values and keys", { search = it })
                    if (showTree && !searching) {
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            LinkButton("Expand all") { folded = emptySet() }
                            LinkButton("Collapse all") { folded = json?.let { containerPaths(it, minDepth = 1) }.orEmpty() }
                        }
                    }
                    when {
                        searching -> SearchResults(json = if (showTree) json else null, lines = lines, query = search)
                        showTree -> Column(Modifier.fillMaxWidth().background(colors.tile, RoundedCornerShape(8.dp)).padding(vertical = 8.dp, horizontal = 4.dp)) {
                            val rows = remember(json, folded) { flattenJson(json!!, folded) }
                            rows.take(limit).forEach { row ->
                                TreeRow(
                                    row, longOpen = row.path in openStrings,
                                    onFold = { folded = if (row.path in folded) folded - row.path else folded + row.path },
                                    onText = { openStrings = if (row.path in openStrings) openStrings - row.path else openStrings + row.path },
                                )
                            }
                            if (rows.size > limit) LinkButton("Show more (${formatCount((rows.size - limit).toLong())} rows left)") { limit += ROW_STEP }
                        }
                        else -> Column(Modifier.fillMaxWidth().background(colors.tile, RoundedCornerShape(8.dp)).padding(8.dp)) {
                            lines.take(limit).forEachIndexed { i, line -> TextLine(i + 1, line) }
                            if (lines.size > limit) LinkButton("Show more (${formatCount((lines.size - limit).toLong())} lines left)") { limit += ROW_STEP }
                        }
                    }
                }
            }
        }
    }
}

/** Matching values with where they are, so a hit deep inside a big document is found without unfolding anything. */
@Composable
private fun SearchResults(json: JsonValue?, lines: List<String>, query: String) {
    val colors = Tracewell.colors
    val hits: List<Pair<String, String>> = remember(json, lines, query) {
        if (json != null) {
            flattenJson(json, emptySet())
                .filter { it.kind != JsonRow.Kind.Open && it.kind != JsonRow.Kind.Close }
                .filter { (it.key?.contains(query, ignoreCase = true) == true) || it.text.contains(query, ignoreCase = true) }
                .map { readablePath(it.path) to it.text.removeSuffix(",") }
        } else {
            lines.mapIndexedNotNull { i, line -> if (line.contains(query, ignoreCase = true)) "line ${i + 1}" to line.trim() else null }
        }
    }
    TwText(
        if (hits.isEmpty()) "No matches" else "${formatCount(hits.size.toLong())} ${if (hits.size == 1) "match" else "matches"}" +
            if (hits.size > MAX_RESULTS) ", showing the first $MAX_RESULTS" else "",
        style = Tracewell.type.caption, color = colors.contentSecondary,
    )
    if (hits.isNotEmpty()) {
        Column(Modifier.fillMaxWidth().background(colors.tile, RoundedCornerShape(8.dp)).padding(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            hits.take(MAX_RESULTS).forEach { (where, what) ->
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    TwText(where, style = Tracewell.type.monoStrong, color = colors.accent)
                    TwText(what, style = Tracewell.type.mono, color = colors.content)
                }
            }
        }
    }
}

/** `/3/email` as `[3].email`. */
private fun readablePath(path: String): String {
    if (path.isEmpty()) return "(root)"
    return path.split('/').filter { it.isNotEmpty() }.joinToString("") { seg -> if (seg.all { it.isDigit() }) "[$seg]" else ".$seg" }.removePrefix(".")
}

@Composable
private fun TextLine(number: Int, line: String) {
    val colors = Tracewell.colors
    Row(Modifier.fillMaxWidth()) {
        TwText(number.toString(), Modifier.width(34.dp), style = Tracewell.type.mono, color = colors.contentSecondary)
        TwText(line.ifEmpty { " " }, Modifier.weight(1f), style = Tracewell.type.mono, color = colors.content)
    }
}

@Composable
private fun TreeRow(row: JsonRow, longOpen: Boolean, onFold: () -> Unit, onText: () -> Unit) {
    val colors = Tracewell.colors
    val isLong = row.kind == JsonRow.Kind.String && row.text.length > LONG_STRING
    Row(Modifier.fillMaxWidth().padding(start = (row.depth * 12).dp), verticalAlignment = Alignment.Top) {
        if (row.foldable) {
            Box(
                Modifier.width(28.dp).heightIn(min = 26.dp).pressable(onClickLabel = if (row.folded) "Expand" else "Collapse", onClick = onFold),
                contentAlignment = Alignment.Center,
            ) { TwIcon(if (row.folded) TwGlyph.Chevron else TwGlyph.ChevronDown, colors.contentSecondary, size = 12.dp) }
        } else {
            Box(Modifier.width(28.dp))
        }
        row.key?.let { TwText("\"$it\": ", style = Tracewell.type.monoStrong, color = colors.accent) }
        val shown = if (isLong && !longOpen) row.text.take(LONG_STRING) + "…\"" else row.text
        Column(Modifier.weight(1f)) {
            TwText(
                shown,
                style = Tracewell.type.mono,
                color = when (row.kind) {
                    JsonRow.Kind.String -> colors.content
                    JsonRow.Kind.Number -> colors.info
                    JsonRow.Kind.Bool, JsonRow.Kind.Null -> colors.warning
                    else -> if (row.folded) colors.content else colors.contentSecondary
                },
            )
            if (isLong) {
                Box(Modifier.heightIn(min = TracewellSpacing.minTouchTarget).pressable(onClickLabel = if (longOpen) "Show less text" else "Show all text", onClick = onText), contentAlignment = Alignment.CenterStart) {
                    TwText(
                        if (longOpen) "Show less" else "Show all (${formatCount((row.text.length - LONG_STRING).toLong())} more characters)",
                        style = Tracewell.type.captionStrong, color = colors.accent,
                    )
                }
            }
        }
    }
}
