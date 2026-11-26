package io.github.dirajnaik20.tracewell.net

import io.github.dirajnaik20.tracewell.core.LogEvent
import io.github.dirajnaik20.tracewell.engine.DbChange

/** The standard reason phrase for a status code. HTTP/2 sends none, so the screen supplies it. */
fun statusWord(code: Int): String = when (code) {
    200 -> "OK"
    201 -> "Created"
    202 -> "Accepted"
    204 -> "No Content"
    301 -> "Moved Permanently"
    302 -> "Found"
    304 -> "Not Modified"
    400 -> "Bad Request"
    401 -> "Unauthorized"
    403 -> "Forbidden"
    404 -> "Not Found"
    405 -> "Method Not Allowed"
    408 -> "Request Timeout"
    409 -> "Conflict"
    410 -> "Gone"
    422 -> "Unprocessable"
    429 -> "Too Many Requests"
    500 -> "Server Error"
    502 -> "Bad Gateway"
    503 -> "Service Unavailable"
    504 -> "Gateway Timeout"
    else -> when (code / 100) {
        2 -> "Success"
        3 -> "Redirect"
        4 -> "Client Error"
        5 -> "Server Error"
        else -> ""
    }
}

/** "401 Unauthorized", or "Failed" when there was no response, or "Pending" while it is in flight. */
fun HttpCall.statusLabel(): String = when {
    state == CallState.Pending -> "Pending"
    statusCode == null -> "Failed"
    else -> "$statusCode ${statusWord(statusCode)}".trim()
}

/** Short, friendly sentence on why a call failed, with a suggestion, for the failures developers meet most. */
data class Explanation(val headline: String, val detail: String)

private enum class ConnectionFailure(val label: String) {
    Timeout("timeout"),
    Unreachable("no connection"),
    Certificate("bad certificate"),
    Cancelled("cancelled"),
    Other("no response"),
}

private fun connectionFailure(error: String): ConnectionFailure = when {
    error.contains("timeout", ignoreCase = true) -> ConnectionFailure.Timeout
    "UnknownHost" in error || "ConnectException" in error || "NoRouteToHost" in error ||
        "UnresolvedAddress" in error || error.equals("no connection", ignoreCase = true) -> ConnectionFailure.Unreachable
    "SSL" in error || error.contains("certificate", ignoreCase = true) -> ConnectionFailure.Certificate
    error.contains("cancel", ignoreCase = true) -> ConnectionFailure.Cancelled
    else -> ConnectionFailure.Other
}

internal fun HttpCall.shortError(): String = connectionFailure(error.orEmpty()).label

fun HttpCall.explanation(): Explanation? {
    val code = statusCode
    if (code == null) {
        if (state == CallState.Pending) return null
        val e = error.orEmpty()
        return when (connectionFailure(e)) {
            ConnectionFailure.Timeout -> Explanation("The server took too long to answer.", "The request timed out. Check the server, or the network speed.")
            ConnectionFailure.Unreachable -> Explanation("The phone could not reach the server.", "There may be no network connection, or the address is wrong.")
            ConnectionFailure.Certificate -> Explanation("The secure connection could not be set up.", "Check the server's certificate and the phone's date and time.")
            ConnectionFailure.Cancelled -> Explanation("The request was cancelled.", "The app stopped waiting for this call.")
            ConnectionFailure.Other -> Explanation("The request failed before an answer came back.", e.ifBlank { "No more detail was given." })
        }
    }
    return when (code) {
        400 -> Explanation("The server could not understand the request.", "Check the request body and parameters.")
        401 -> Explanation("The server did not accept your login.", "The token may have expired or been revoked. Check whether the stored token is stale.")
        403 -> Explanation("You are signed in but not allowed to do this.", "Check the account's permissions for this endpoint.")
        404 -> Explanation("That address does not exist on the server.", "Check the URL and the ids in the path.")
        408 -> Explanation("The server gave up waiting for the request.", "The request may have been too slow to send.")
        409 -> Explanation("The request clashes with the server's current data.", "Someone may have changed the same item.")
        429 -> Explanation("Too many requests.", "The server asked the app to slow down.")
        in 500..599 -> Explanation("The server had a problem.", "This is usually not caused by the app. Try again, or check the server logs.")
        else -> null
    }
}

private val sensitiveNames = listOf("authorization", "cookie", "token", "secret", "api-key", "apikey", "password", "x-auth")

/** True for headers that carry credentials, so the screen masks them until the developer reveals them. */
fun isSensitiveHeader(name: String): Boolean = name.lowercase().let { lower -> sensitiveNames.any { it in lower } }

/** The call as a `curl` command that can be pasted into a terminal. */
fun HttpCall.toCurl(): String = buildString {
    fun quote(s: String) = "'" + s.replace("'", "'\\''") + "'"
    append("curl")
    if (method != "GET") append(" -X ").append(method)
    append(' ').append(quote(url))
    requestHeaders
        .filterNot { it.name.equals("Host", true) || it.name.equals("Content-Length", true) || it.name.equals("Accept-Encoding", true) }
        .forEach { append(" \\\n  -H ").append(quote("${it.name}: ${it.value}")) }
    requestBody?.text?.let { append(" \\\n  --data-raw ").append(quote(it)) }
}

/** The call as a Markdown prompt for an AI assistant. Credentials are masked. */
fun HttpCall.toPrompt(logs: List<LogEvent>, changes: List<DbChange>): String = buildString {
    fun masked(h: HttpHeader) = if (isSensitiveHeader(h.name)) "${h.name}: ••••" else "${h.name}: ${h.value}"
    appendLine("# Debugging request: API call")
    appendLine()
    appendLine("`$method $url` returned **${statusLabel()}**" + (durationMillis?.let { " in $it ms" } ?: ""))
    explanation()?.let { appendLine(); appendLine("Plain-language summary: ${it.headline} ${it.detail}") }
    error?.let { appendLine(); appendLine("Error: $it") }
    appendLine()
    appendLine("## Request headers")
    appendLine("```")
    requestHeaders.forEach { appendLine(masked(it)) }
    appendLine("```")
    requestBody?.text?.let { appendLine("## Request body"); appendLine("```"); appendLine(it); appendLine("```") }
    appendLine("## Response headers")
    appendLine("```")
    responseHeaders.forEach { appendLine(masked(it)) }
    appendLine("```")
    responseBody?.text?.let { appendLine("## Response body"); appendLine("```"); appendLine(it); appendLine("```") }
    if (logs.isNotEmpty()) {
        appendLine("## Log lines during the call")
        appendLine("```")
        logs.takeLast(30).forEach { appendLine("${it.level.word} [${it.tag}] ${it.message}") }
        appendLine("```")
    }
    if (changes.isNotEmpty()) {
        appendLine("## Database changes during the call")
        changes.forEach { appendLine("- ${it.summary}" + if (it.detail.isNotEmpty()) " (${it.detail})" else "") }
    }
}

/** Log lines and database changes that happened while a call was in flight, with a little slack either side. */
class AroundCall(val logs: List<LogEvent>, val changes: List<DbChange>) {
    val isEmpty: Boolean get() = logs.isEmpty() && changes.isEmpty()
}

fun aroundCall(call: HttpCall, logs: List<LogEvent>, changes: List<DbChange>, slackMillis: Long = 250): AroundCall {
    val from = call.startMillis - slackMillis
    val to = call.endMillis + slackMillis
    return AroundCall(
        logs = logs.filter { it.timeMillis in from..to },
        changes = changes.filter { it.timeMillis in from..to }.sortedBy { it.timeMillis },
    )
}

/** Filters for the call list. */
data class NetworkQuery(
    val text: String = "",
    val method: String? = null,
    val status: StatusGroup = StatusGroup.All,
) {
    fun accepts(call: HttpCall): Boolean =
        (method == null || call.method.equals(method, ignoreCase = true)) &&
            status.accepts(call) &&
            (text.isBlank() || call.url.contains(text, ignoreCase = true) ||
                call.requestBody?.text?.contains(text, ignoreCase = true) == true ||
                call.responseBody?.text?.contains(text, ignoreCase = true) == true)
}

enum class StatusGroup(val label: String) {
    All("All statuses"), Success("2xx Success"), Redirect("3xx"), ClientError("4xx Client"), ServerError("5xx Server"), Failed("Failed");

    fun accepts(call: HttpCall): Boolean = when (this) {
        All -> true
        Failed -> call.state == CallState.Failed
        else -> call.statusCode?.let { it / 100 } == when (this) {
            Success -> 2
            Redirect -> 3
            ClientError -> 4
            ServerError -> 5
            else -> -1
        }
    }
}

/** Numbers for the summary strip. Calls still in flight count towards the total but not the average. */
data class NetworkStats(val total: Int, val failed: Int, val averageMillis: Long?, val p95Millis: Long?, val recentDurations: List<Pair<Long, Boolean>>) {
    val failedPercent: Double get() = if (total == 0) 0.0 else failed * 100.0 / total

    companion object {
        fun of(calls: List<HttpCall>, barCount: Int = 24): NetworkStats {
            val finished = calls.filter { it.durationMillis != null }
            val sorted = finished.mapNotNull { it.durationMillis }.sorted()
            return NetworkStats(
                total = calls.size,
                failed = calls.count { it.isFailure },
                averageMillis = if (sorted.isEmpty()) null else sorted.sum() / sorted.size,
                p95Millis = if (sorted.isEmpty()) null else sorted[((sorted.size - 1) * 95 / 100)],
                // Oldest first, so the bars read left to right in time.
                recentDurations = finished.take(barCount).reversed().map { (it.durationMillis ?: 0L) to it.isFailure },
            )
        }
    }
}
