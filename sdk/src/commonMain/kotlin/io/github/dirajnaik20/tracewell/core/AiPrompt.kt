package io.github.dirajnaik20.tracewell.core

object AiPrompt {
    const val SYSTEM = """Explain an Android app crash or error to the developer who wrote the app.
Write in plain English, in exactly three sections, each starting on its own line with these headings:
LIKELY CAUSE:
WHERE TO LOOK:
SUGGESTED FIX:
Write 1–3 lines under WHERE TO LOOK, each in the format File.kt:line  function.
Keep the whole answer under 120 words. Use inline code for identifiers.
Only name files that appear in the stack trace or log lines."""

    fun forCrash(crash: CrashRecord, summary: CrashSummary, logsAround: List<LogEvent>): String =
        Redactor.redact(PromptBuilder.build(crash, summary, logsAround))

    fun forLogLine(event: LogEvent, logsAround: List<LogEvent>): String =
        Redactor.redact(PromptBuilder.buildForLine(event, logsAround))
}

object AiAnswerParser {
    private val heading = Regex(
        """^[ \t]*(?:#{1,6}[ \t]*)?(\*\*)?[ \t]*(LIKELY CAUSE|WHERE TO LOOK|SUGGESTED FIX)[ \t]*(\*\*)?[ \t]*:""",
        setOf(RegexOption.IGNORE_CASE, RegexOption.MULTILINE),
    )

    fun parse(text: String): AiResult.Answer {
        val headings = heading.findAll(text).toList()
        val sections = headings.mapIndexed { index, match ->
            val end = headings.getOrNull(index + 1)?.range?.first ?: text.length
            val body = text.substring(match.range.last + 1, end).trim()
            val boldAroundColon = match.groupValues[1].isNotEmpty() && match.groupValues[3].isEmpty()
            match.groupValues[2].uppercase() to
                (if (boldAroundColon) body.removePrefix("**").trimStart() else body)
        }.toMap()
        val cause = sections["LIKELY CAUSE"]
        val locations = sections["WHERE TO LOOK"]
        val fix = sections["SUGGESTED FIX"]
        if (cause == null || locations == null || fix == null) {
            return AiResult.Answer(text.trim(), emptyList(), "")
        }
        return AiResult.Answer(cause, locations.lineSequence().map(String::trim).filter(String::isNotEmpty).toList(), fix)
    }
}
