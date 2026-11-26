package io.github.dirajnaik20.tracewell.core

import io.github.dirajnaik20.tracewell.net.isSensitiveHeader

object Redactor {
    private val field = Regex(
        """(?<![A-Za-z0-9_.-])["']?([A-Za-z][A-Za-z0-9_.-]*)["']?[ \t]*([:=])[ \t]*""",
    )
    private val assignedValue = Regex("""(?:(?:Basic|Bearer)[ \t]+)?[^\s&,;]+""", RegexOption.IGNORE_CASE)
    private val bearer = Regex("""(\bBearer[ \t]+)[^\s,;"'<>\x60\])}]+""", RegexOption.IGNORE_CASE)
    private val jwt = Regex("""\beyJ[A-Za-z0-9_-]*\.[A-Za-z0-9_-]+\.[A-Za-z0-9_-]+""")
    private const val EMAIL_LOCAL_CHARS = "A-Za-z0-9.!#\$%&'*+/=?^_{|}~-"
    private val email = Regex("""(?<![$EMAIL_LOCAL_CHARS])[$EMAIL_LOCAL_CHARS]+@[A-Za-z0-9-]+(?:\.[A-Za-z0-9-]+)+""")
    private val apiKey = Regex("""(?<![A-Za-z0-9_-])(?:gsk_|sk-(?:ant-)?)[A-Za-z0-9_-]+""")
    private val longKey = Regex("""(?<![A-Za-z0-9_+/-])[A-Za-z0-9_+/-]{32,}={0,2}(?![A-Za-z0-9_+/-])""")
    private val diagnosticReference = Regex(
        // Match whole references so a long class, directory or source file name stays readable.
        """\bat[ \t]+[^\s()]+\([^)\r\n]*\)|""" +
            """(?<![A-Za-z0-9_.$/\\-])(?:[A-Za-z]:)?[A-Za-z0-9_.$/\\-]+\.""" +
            """[A-Za-z][A-Za-z0-9]{0,9}(?::\d+)?(?![A-Za-z0-9_./\\+-])""" +
            """(?:[ \t]+in[ \t]+[A-Za-z0-9_$<>-]+)?|""" +
            """(?<![A-Za-z0-9_.$/\\:-])(?:[A-Za-z]:[\\/]|\.{1,2}[\\/]|/)""" +
            """[A-Za-z0-9_.$-][A-Za-z0-9_.$/\\-]*[\\/][A-Za-z0-9_.$-]+(?![A-Za-z0-9_+/-])""",
    )

    fun redact(text: String): String {
        val masked = maskFields(text)
            .let { bearer.replace(it) { match -> match.groupValues[1] + PromptBuilder.MASK } }
            .let { jwt.replace(it, PromptBuilder.MASK) }
            .let { email.replace(it, PromptBuilder.MASK) }
            .let { apiKey.replace(it, PromptBuilder.MASK) }
        val references by lazy { diagnosticReference.findAll(masked).map { it.range }.toList() }
        return longKey.replace(masked) { match ->
            if (references.any { match.range.first in it && match.range.last in it }) match.value
            else PromptBuilder.MASK
        }
    }

    private fun maskFields(text: String): String = buildString {
        var cursor = 0
        val references by lazy { diagnosticReference.findAll(text).map { it.range }.toList() }
        for (match in field.findAll(text)) {
            if (match.range.first < cursor || !isSensitiveHeader(match.groupValues[1])) continue
            if (references.any { match.range.first in it && match.range.last in it }) continue
            val start = match.range.last + 1
            val quote = text.getOrNull(start)?.takeIf { it == '"' || it == '\'' }
            val quotedEnd = quote?.let { findQuotedEnd(text, start, it) }
            val end = when {
                quotedEnd != null -> quotedEnd
                quote != null || match.groupValues[2] == ":" -> {
                    var endOfLine = start
                    while (endOfLine < text.length && text[endOfLine] !in "\r\n") endOfLine++
                    endOfLine
                }
                else -> assignedValue.matchAt(text, start)?.range?.last?.plus(1) ?: start
            }
            if (end == start) continue
            append(text, cursor, start)
            if (quotedEnd != null) append(quote)
            append(PromptBuilder.MASK)
            if (quotedEnd != null) append(quote)
            cursor = end
        }
        append(text, cursor, text.length)
    }

    private fun findQuotedEnd(text: String, start: Int, quote: Char): Int? {
        var escaped = false
        for (index in start + 1 until text.length) {
            val character = text[index]
            if (character in "\r\n") break
            if (!escaped && character == quote) return index + 1
            escaped = !escaped && character == '\\'
        }
        return null
    }
}
