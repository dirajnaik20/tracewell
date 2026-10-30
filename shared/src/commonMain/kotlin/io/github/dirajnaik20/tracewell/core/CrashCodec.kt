package io.github.dirajnaik20.tracewell.core

/** Plain-text form of a [CrashRecord], written by the crash hook just before the process dies. */
object CrashCodec {
    private const val HEADER = "tracewell-crash-v1"
    private const val SEPARATOR = "---"

    fun encode(crash: CrashRecord): String = buildString {
        appendLine(HEADER)
        appendLine("time=${crash.timeMillis}")
        appendLine("type=${escape(crash.exceptionType)}")
        appendLine("message=${crash.message?.let { escape(it) } ?: NO_MESSAGE}")
        appendLine("location=${escape(crash.location)}")
        appendLine(SEPARATOR)
        crash.stackTrace.forEach(::appendLine)
    }

    /** Returns null for anything that is not a complete record, so a torn write is ignored. */
    fun decode(text: String): CrashRecord? {
        val lines = text.lines()
        if (lines.firstOrNull() != HEADER) return null
        val separatorAt = lines.indexOf(SEPARATOR)
        if (separatorAt < 0) return null
        val fields = lines.subList(1, separatorAt).mapNotNull { line ->
            line.indexOf('=').takeIf { it > 0 }?.let { line.substring(0, it) to line.substring(it + 1) }
        }.toMap()
        val time = fields["time"]?.toLongOrNull() ?: return null
        val type = fields["type"]?.let(::unescape) ?: return null
        val location = fields["location"]?.let(::unescape) ?: return null
        val rawMessage = fields["message"] ?: return null
        val message = if (rawMessage == NO_MESSAGE) null else unescape(rawMessage)
        val trace = lines.drop(separatorAt + 1).dropLastWhile { it.isEmpty() }
        return CrashRecord(time, type, message, location, trace)
    }

    // Backslash then dash can never come out of escape(), so it is safe as the "no message" marker.
    private const val NO_MESSAGE = "\\-"

    private fun escape(text: String) = text.replace("\\", "\\\\").replace("\n", "\\n").replace("\r", "\\r")

    private fun unescape(text: String): String {
        val out = StringBuilder()
        var i = 0
        while (i < text.length) {
            val c = text[i]
            if (c == '\\' && i + 1 < text.length) {
                out.append(
                    when (text[i + 1]) {
                        'n' -> '\n'
                        'r' -> '\r'
                        else -> text[i + 1]
                    },
                )
                i += 2
            } else {
                out.append(c)
                i++
            }
        }
        return out.toString()
    }
}
