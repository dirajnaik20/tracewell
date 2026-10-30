package io.github.dirajnaik20.tracewell.core

enum class LogLevel(val word: String) {
    Verbose("Verbose"),
    Debug("Debug"),
    Info("Info"),
    Warning("Warning"),
    Error("Error"),
    Fatal("Fatal"),
}

/** One raw log line from the platform log source. */
data class LogEvent(
    val timeMillis: Long,
    val level: LogLevel,
    val tag: String,
    val message: String,
    val thread: String = "main",
)

/** A run of identical lines collapsed into one row ("×24"). */
data class LogGroup(
    val first: LogEvent,
    val lastTimeMillis: Long,
    val count: Int,
)

/** A crash record written by the platform hook before the process died. */
data class CrashRecord(
    val timeMillis: Long,
    val exceptionType: String,
    val message: String?,
    val location: String,
    val stackTrace: List<String>,
)

enum class LogFilter(val label: String) {
    ErrorsAndWarnings("Errors & Warnings"),
    Info("Info"),
    All("All");

    fun accepts(level: LogLevel): Boolean = when (this) {
        ErrorsAndWarnings -> level >= LogLevel.Warning
        Info -> level >= LogLevel.Info
        All -> true
    }
}
