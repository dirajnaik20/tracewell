package io.github.dirajnaik20.tracewell.net

/** A tiny JSON reader, so the body viewer needs no library that could clash with the host app's versions. */
sealed interface JsonValue {
    data class Obj(val fields: List<Pair<String, JsonValue>>) : JsonValue
    data class Arr(val items: List<JsonValue>) : JsonValue
    data class Str(val value: String) : JsonValue
    data class Num(val raw: String) : JsonValue
    data class Bool(val value: Boolean) : JsonValue
    data object Null : JsonValue
}

/** Returns null if [text] is not complete, valid JSON. */
fun parseJson(text: String): JsonValue? = try {
    JsonReader(text).run { val v = value(); skipSpace(); if (pos == src.length) v else null }
} catch (e: IllegalArgumentException) {
    null
}

/** Encodes [s] as a JSON string literal, including the surrounding quotes. */
fun jsonQuote(s: String): String = buildString {
    append('"')
    for (character in s) {
        when (character) {
            '"' -> append("\\\"")
            '\\' -> append("\\\\")
            '\b' -> append("\\b")
            '\u000C' -> append("\\f")
            '\n' -> append("\\n")
            '\r' -> append("\\r")
            '\t' -> append("\\t")
            in '\u0000'..'\u001F', '\u2028', '\u2029' -> {
                append("\\u")
                append(character.code.toString(16).padStart(4, '0'))
            }
            else -> append(character)
        }
    }
    append('"')
}

private class JsonReader(val src: String) {
    var pos = 0

    fun skipSpace() {
        while (pos < src.length && src[pos].isWhitespace()) pos++
    }

    private fun fail(): Nothing = throw IllegalArgumentException("bad json at $pos")

    fun value(depth: Int = 0): JsonValue {
        if (depth > 200) fail()
        skipSpace()
        if (pos >= src.length) fail()
        return when (src[pos]) {
            '{' -> obj(depth)
            '[' -> arr(depth)
            '"' -> JsonValue.Str(string())
            't' -> literal("true", JsonValue.Bool(true))
            'f' -> literal("false", JsonValue.Bool(false))
            'n' -> literal("null", JsonValue.Null)
            else -> number()
        }
    }

    private fun literal(word: String, v: JsonValue): JsonValue {
        if (!src.startsWith(word, pos)) fail()
        pos += word.length
        return v
    }

    private fun number(): JsonValue {
        val start = pos
        while (pos < src.length && (src[pos].isDigit() || src[pos] in "+-.eE")) pos++
        if (pos == start || src.substring(start, pos).toDoubleOrNull() == null) fail()
        return JsonValue.Num(src.substring(start, pos))
    }

    private fun string(): String {
        pos++ // opening quote
        val out = StringBuilder()
        while (true) {
            if (pos >= src.length) fail()
            val c = src[pos++]
            when (c) {
                '"' -> return out.toString()
                '\\' -> {
                    if (pos >= src.length) fail()
                    when (val e = src[pos++]) {
                        'n' -> out.append('\n')
                        't' -> out.append('\t')
                        'r' -> out.append('\r')
                        'b' -> out.append('\b')
                        'f' -> out.append('\u000C')
                        'u' -> {
                            if (pos + 4 > src.length) fail()
                            out.append(src.substring(pos, pos + 4).toIntOrNull(16)?.toChar() ?: fail())
                            pos += 4
                        }
                        else -> out.append(e)
                    }
                }
                else -> out.append(c)
            }
        }
    }

    private fun obj(depth: Int): JsonValue {
        pos++
        val fields = mutableListOf<Pair<String, JsonValue>>()
        skipSpace()
        if (pos < src.length && src[pos] == '}') { pos++; return JsonValue.Obj(fields) }
        while (true) {
            skipSpace()
            if (pos >= src.length || src[pos] != '"') fail()
            val key = string()
            skipSpace()
            if (pos >= src.length || src[pos] != ':') fail()
            pos++
            fields += key to value(depth + 1)
            skipSpace()
            if (pos >= src.length) fail()
            when (src[pos++]) {
                ',' -> continue
                '}' -> return JsonValue.Obj(fields)
                else -> fail()
            }
        }
    }

    private fun arr(depth: Int): JsonValue {
        pos++
        val items = mutableListOf<JsonValue>()
        skipSpace()
        if (pos < src.length && src[pos] == ']') { pos++; return JsonValue.Arr(items) }
        while (true) {
            items += value(depth + 1)
            skipSpace()
            if (pos >= src.length) fail()
            when (src[pos++]) {
                ',' -> continue
                ']' -> return JsonValue.Arr(items)
                else -> fail()
            }
        }
    }
}

/** One line of the tree view. [path] identifies a fold point so its collapsed state can be remembered. */
data class JsonRow(
    val depth: Int,
    val key: String?,
    /** What follows the key: a value like `"abc"` or `42`, or an opening bracket (with a preview when folded). */
    val text: String,
    val kind: Kind,
    val path: String,
    val foldable: Boolean,
    val folded: Boolean,
) {
    enum class Kind { String, Number, Bool, Null, Open, Close }
}

private fun JsonValue.isPrimitive() = this !is JsonValue.Obj && this !is JsonValue.Arr

/** A short value for a preview: long strings are cut. */
private fun JsonValue.short(max: Int = 28): String = when (this) {
    is JsonValue.Str -> "\"" + (if (value.length > max) value.take(max) + "…" else value).replace("\n", " ") + "\""
    is JsonValue.Num -> raw
    is JsonValue.Bool -> value.toString()
    JsonValue.Null -> "null"
    is JsonValue.Obj -> "{…}"
    is JsonValue.Arr -> "[…]"
}

/** What a folded object or array says about itself, so a long list of folded items is still readable. */
private fun preview(v: JsonValue): String = when (v) {
    is JsonValue.Obj -> {
        val shown = v.fields.filter { it.second.isPrimitive() }.take(3)
        val more = v.fields.size - shown.size
        val body = shown.joinToString(", ") { "\"${it.first}\": ${it.second.short()}" }
        "{ " + body + (if (more > 0) (if (body.isEmpty()) "" else " · ") + "+$more more" else "") + " }"
    }
    is JsonValue.Arr -> {
        val shown = v.items.filter { it.isPrimitive() }.take(4)
        val body = if (shown.size == v.items.size) shown.joinToString(", ") { it.short(16) } else ""
        "[ ${v.items.size} ${if (v.items.size == 1) "item" else "items"}" + (if (body.isEmpty()) "" else ": $body") + " ]"
    }
    else -> ""
}

/** Flattens [root] to the visible rows, leaving out everything inside folded objects and arrays. */
fun flattenJson(root: JsonValue, folded: Set<String>): List<JsonRow> {
    val rows = mutableListOf<JsonRow>()
    fun walk(v: JsonValue, key: String?, depth: Int, path: String, trailingComma: Boolean) {
        val comma = if (trailingComma) "," else ""
        when (v) {
            is JsonValue.Obj -> {
                if (v.fields.isEmpty()) { rows += JsonRow(depth, key, "{}$comma", JsonRow.Kind.Open, path, false, false); return }
                if (path in folded) { rows += JsonRow(depth, key, preview(v) + comma, JsonRow.Kind.Open, path, true, true); return }
                rows += JsonRow(depth, key, "{", JsonRow.Kind.Open, path, true, false)
                v.fields.forEachIndexed { i, (k, child) -> walk(child, k, depth + 1, "$path/$k", i < v.fields.lastIndex) }
                rows += JsonRow(depth, null, "}$comma", JsonRow.Kind.Close, path, false, false)
            }
            is JsonValue.Arr -> {
                if (v.items.isEmpty()) { rows += JsonRow(depth, key, "[]$comma", JsonRow.Kind.Open, path, false, false); return }
                if (path in folded) { rows += JsonRow(depth, key, preview(v) + comma, JsonRow.Kind.Open, path, true, true); return }
                rows += JsonRow(depth, key, "[", JsonRow.Kind.Open, path, true, false)
                v.items.forEachIndexed { i, child -> walk(child, null, depth + 1, "$path/$i", i < v.items.lastIndex) }
                rows += JsonRow(depth, null, "]$comma", JsonRow.Kind.Close, path, false, false)
            }
            is JsonValue.Str -> rows += JsonRow(depth, key, "\"${v.value}\"$comma", JsonRow.Kind.String, path, false, false)
            is JsonValue.Num -> rows += JsonRow(depth, key, v.raw + comma, JsonRow.Kind.Number, path, false, false)
            is JsonValue.Bool -> rows += JsonRow(depth, key, v.value.toString() + comma, JsonRow.Kind.Bool, path, false, false)
            JsonValue.Null -> rows += JsonRow(depth, key, "null$comma", JsonRow.Kind.Null, path, false, false)
        }
    }
    walk(root, null, 0, "", false)
    return rows
}

/** The paths of every object and array nested [minDepth] levels or deeper, to start a big document partly folded. */
fun containerPaths(root: JsonValue, minDepth: Int): Set<String> {
    val paths = mutableSetOf<String>()
    fun walk(v: JsonValue, depth: Int, path: String) {
        when (v) {
            is JsonValue.Obj -> {
                if (depth >= minDepth && v.fields.isNotEmpty()) paths += path
                v.fields.forEach { (k, child) -> walk(child, depth + 1, "$path/$k") }
            }
            is JsonValue.Arr -> {
                if (depth >= minDepth && v.items.isNotEmpty()) paths += path
                v.items.forEachIndexed { i, child -> walk(child, depth + 1, "$path/$i") }
            }
            else -> Unit
        }
    }
    walk(root, 0, "")
    return paths
}

/** "Array · 500 items" or "Object · 12 keys". */
fun describeJson(root: JsonValue): String = when (root) {
    is JsonValue.Arr -> "Array · ${root.items.size} ${if (root.items.size == 1) "item" else "items"}"
    is JsonValue.Obj -> "Object · ${root.fields.size} ${if (root.fields.size == 1) "key" else "keys"}"
    else -> "Value"
}

/** The whole document indented two spaces, for the Raw view. */
fun prettyJson(root: JsonValue): String = flattenJson(root, emptySet()).joinToString("\n") { row ->
    "  ".repeat(row.depth) + (row.key?.let { "\"$it\": " } ?: "") + row.text
}

/** True if the text starts like a JSON document. It may still be cut off or invalid. */
fun looksLikeJson(text: String): Boolean {
    val first = text.firstOrNull { !it.isWhitespace() } ?: return false
    return first == '{' || first == '['
}

/**
 * Indents JSON text without needing it to be valid, so a body that was cut off at the size limit, or has a small
 * mistake in it, is still laid out one value per line. Strings are left exactly as they are. Whitespace outside
 * strings is replaced, so formatting already-formatted text changes nothing.
 */
fun prettyPrintLenient(text: String, indentSize: Int = 2): String {
    val out = StringBuilder(text.length + text.length / 3)
    var depth = 0
    var inString = false
    var escaped = false
    fun newline() {
        out.append('\n')
        repeat(depth * indentSize) { out.append(' ') }
    }
    var i = 0
    while (i < text.length) {
        val c = text[i]
        if (inString) {
            out.append(c)
            if (escaped) escaped = false else if (c == '\\') escaped = true else if (c == '"') inString = false
            i++
            continue
        }
        when (c) {
            '"' -> { inString = true; out.append(c) }
            '{', '[' -> {
                var j = i + 1
                while (j < text.length && text[j].isWhitespace()) j++
                val closer = if (c == '{') '}' else ']'
                if (j < text.length && text[j] == closer) { out.append(c).append(closer); i = j } else { out.append(c); depth++; newline() }
            }
            '}', ']' -> { if (depth > 0) depth--; newline(); out.append(c) }
            ',' -> { out.append(c); newline() }
            ':' -> out.append(": ")
            ' ', '\t', '\n', '\r' -> Unit
            else -> out.append(c)
        }
        i++
    }
    return out.toString()
}

/** `a=1&b=hello%20world` as name and value pairs, for form bodies. */
fun decodeForm(text: String): List<Pair<String, String>> =
    text.split('&').filter { it.isNotEmpty() }.map { part ->
        val name = part.substringBefore('=')
        val value = if ('=' in part) part.substringAfter('=') else ""
        percentDecode(name) to percentDecode(value)
    }

private fun percentDecode(s: String): String {
    if ('%' !in s && '+' !in s) return s
    val bytes = ArrayList<Byte>(s.length)
    var i = 0
    while (i < s.length) {
        val c = s[i]
        when {
            c == '+' -> { bytes += ' '.code.toByte(); i++ }
            c == '%' && i + 2 < s.length && s.substring(i + 1, i + 3).toIntOrNull(16) != null -> {
                bytes += s.substring(i + 1, i + 3).toInt(16).toByte(); i += 3
            }
            else -> { bytes += c.toString().encodeToByteArray().toList(); i++ }
        }
    }
    return bytes.toByteArray().decodeToString()
}
