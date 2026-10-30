package io.github.dirajnaik20.tracewell.core

data class TableContext(
    val name: String,
    val columns: List<String>,
    val rows: List<Map<String, String>>,
)

/** Builds the "Copy for AI" prompt as Markdown. No model involved; it is a template. */
object PromptBuilder {
    const val CONTEXT_LINES = 50
    const val MASK = "••••"

    private val privateColumnHints = listOf("email", "phone", "token", "password", "secret")

    fun isPrivateColumn(name: String): Boolean =
        privateColumnHints.any { name.contains(it, ignoreCase = true) }

    fun build(
        crash: CrashRecord,
        summary: CrashSummary,
        logsAround: List<LogEvent>,
        table: TableContext? = null,
        includePrivate: Boolean = false,
    ): String = buildString {
        appendLine("# Debugging request")
        appendLine()
        appendLine("## Error")
        appendLine("`${crash.exceptionType}` at `${crash.location}`")
        crash.message?.let { appendLine(it) }
        appendLine()
        appendLine("Plain-language summary: ${summary.whatHappened}")
        appendLine()
        appendLine("## Stack trace")
        appendLine("```")
        crash.stackTrace.forEach(::appendLine)
        appendLine("```")
        appendLine()
        val lines = logsAround.takeLast(CONTEXT_LINES)
        appendLine("## Last ${lines.size} log lines")
        appendLine("```")
        lines.forEach { appendLine("${it.level.word} [${it.tag}] ${it.message}") }
        appendLine("```")
        if (table != null) {
            appendLine()
            appendLine("## Table `${table.name}`")
            appendLine("Columns: ${table.columns.joinToString(", ")}")
            appendLine()
            appendLine("| " + table.columns.joinToString(" | ") + " |")
            appendLine("|" + table.columns.joinToString("|") { " --- " } + "|")
            table.rows.forEach { row ->
                appendLine("| " + table.columns.joinToString(" | ") { col ->
                    if (!includePrivate && isPrivateColumn(col)) MASK else row[col].orEmpty()
                } + " |")
            }
        }
    }
}
