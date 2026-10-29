package io.github.dirajnaik20.tracewell.engine

import kotlin.math.round

/** 2840 -> "2,840". */
fun formatCount(n: Long): String {
    val digits = n.toString()
    val negative = digits.startsWith("-")
    val body = if (negative) digits.drop(1) else digits
    val grouped = body.reversed().chunked(3).joinToString(",").reversed()
    return if (negative) "-$grouped" else grouped
}

/** 6_500_000 -> "6.2 MB". */
fun formatBytes(bytes: Long): String {
    fun oneDecimal(value: Double) = (round(value * 10) / 10).toString()
    return when {
        bytes < 1024 -> "$bytes B"
        bytes < 1024 * 1024 -> "${oneDecimal(bytes / 1024.0)} KB"
        else -> "${oneDecimal(bytes / (1024.0 * 1024.0))} MB"
    }
}

/** 4_000 -> "4s ago", 90_000 -> "1m ago". */
fun formatAgo(elapsedMillis: Long): String {
    val seconds = (elapsedMillis / 1000).coerceAtLeast(0)
    return when {
        seconds < 60 -> "${seconds}s ago"
        seconds < 3600 -> "${seconds / 60}m ago"
        seconds < 86_400 -> "${seconds / 3600}h ago"
        else -> "${seconds / 86_400}d ago"
    }
}

fun currentTimeMillis(): Long = kotlin.time.Clock.System.now().toEpochMilliseconds()
