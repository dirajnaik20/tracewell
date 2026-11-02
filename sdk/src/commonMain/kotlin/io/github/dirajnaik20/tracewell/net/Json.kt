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
    /** What follows the key: a value like `"abc"` or `42`, or an opening bracket with a count when folded. */
    val text: String,
    val kind: Kind,
    val path: String,
    val foldable: Boolean,
    val folded: Boolean,
) {
    enum class Kind { String, Number, Bool, Null, Open, Close }
}

/** Flattens [root] to the visible rows, leaving out everything inside folded objects and arrays. */
fun flattenJson(root: JsonValue, folded: Set<String>): List<JsonRow> {
    val rows = mutableListOf<JsonRow>()
    fun walk(v: JsonValue, key: String?, depth: Int, path: String, trailingComma: Boolean) {
        val comma = if (trailingComma) "," else ""
        when (v) {
            is JsonValue.Obj -> {
                val isFolded = path in folded
                if (v.fields.isEmpty()) { rows += JsonRow(depth, key, "{}$comma", JsonRow.Kind.Open, path, false, false); return }
                if (isFolded) { rows += JsonRow(depth, key, "{ ${v.fields.size} }$comma", JsonRow.Kind.Open, path, true, true); return }
                rows += JsonRow(depth, key, "{", JsonRow.Kind.Open, path, true, false)
                v.fields.forEachIndexed { i, (k, child) -> walk(child, k, depth + 1, "$path/$k", i < v.fields.lastIndex) }
                rows += JsonRow(depth, null, "}$comma", JsonRow.Kind.Close, path, false, false)
            }
            is JsonValue.Arr -> {
                val isFolded = path in folded
                if (v.items.isEmpty()) { rows += JsonRow(depth, key, "[]$comma", JsonRow.Kind.Open, path, false, false); return }
                if (isFolded) { rows += JsonRow(depth, key, "[ ${v.items.size} ]$comma", JsonRow.Kind.Open, path, true, true); return }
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

/** The whole document indented two spaces, for the Raw view. */
fun prettyJson(root: JsonValue): String = flattenJson(root, emptySet()).joinToString("\n") { row ->
    "  ".repeat(row.depth) + (row.key?.let { "\"$it\": " } ?: "") + row.text
}
