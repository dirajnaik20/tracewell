package io.github.dirajnaik20.tracewell.net

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.getAndUpdate
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update

data class HttpHeader(val name: String, val value: String)

/**
 * A request or response body. [text] is null for binary content. [sizeBytes] is the real size even when [text] was
 * cut short because it was too long to keep ([truncated]).
 */
data class HttpBody(val text: String?, val sizeBytes: Long, val contentType: String?, val truncated: Boolean = false)

enum class CallState { Pending, Done, Failed }

/** One API call the app made, from the moment it was sent until it finished or failed. */
data class HttpCall(
    val id: Long,
    val startMillis: Long,
    val method: String,
    val url: String,
    val requestHeaders: List<HttpHeader> = emptyList(),
    val requestBody: HttpBody? = null,
    val state: CallState = CallState.Pending,
    val durationMillis: Long? = null,
    val statusCode: Int? = null,
    val statusMessage: String? = null,
    val protocol: String? = null,
    val responseHeaders: List<HttpHeader> = emptyList(),
    val responseBody: HttpBody? = null,
    /** Set when the call failed before any response: timeout, no connection, bad certificate. */
    val error: String? = null,
) {
    val host: String get() = url.substringAfter("://", url).substringBefore('/').substringBefore('?')

    /** Path and query, for example `/api/v1/leads?page=2`. */
    val path: String
        get() {
            val afterHost = url.substringAfter("://", url).let { rest ->
                val cut = rest.indexOfFirst { it == '/' || it == '?' }
                if (cut < 0) "" else rest.substring(cut)
            }
            return if (afterHost.isEmpty()) "/" else if (afterHost.startsWith("?")) "/$afterHost" else afterHost
        }

    val isFailure: Boolean get() = state == CallState.Failed || (statusCode ?: 0) >= 400
    val isPending: Boolean get() = state == CallState.Pending
    val endMillis: Long get() = startMillis + (durationMillis ?: 0L)
    val totalBytes: Long get() = (responseBody?.sizeBytes ?: 0L)
}

/**
 * The calls captured so far, newest first, kept in memory only. Written from OkHttp's own threads and read by the
 * screen, so every change is one atomic update of a single state.
 */
class NetworkStore(private val capacity: Int = 500, private val maxTextChars: Long = 24_000_000) {
    private data class State(val calls: List<HttpCall>, val nextId: Long, val total: Long)

    /** Drops the oldest calls once their bodies together hold more text than [maxTextChars], so memory stays bounded. */
    private fun trimmed(calls: List<HttpCall>): List<HttpCall> {
        var chars = calls.sumOf { (it.requestBody?.text?.length ?: 0) + (it.responseBody?.text?.length ?: 0).toLong() }
        if (chars <= maxTextChars) return calls
        val kept = calls.toMutableList()
        while (kept.size > 1 && chars > maxTextChars) {
            val dropped = kept.removeAt(kept.lastIndex)
            chars -= (dropped.requestBody?.text?.length ?: 0) + (dropped.responseBody?.text?.length ?: 0)
        }
        return kept
    }

    private val state = MutableStateFlow(State(emptyList(), nextId = 1, total = 0))
    private val interceptorSeen = MutableStateFlow(false)

    val calls: Flow<List<HttpCall>> get() = state.map { it.calls }
    val snapshot: List<HttpCall> get() = state.value.calls

    /** How many calls were captured since the app started, including ones that have scrolled out of [snapshot]. */
    val totalSeen: Long get() = state.value.total

    /** True once a Tracewell interceptor has been created. Until then the screen explains how to add one. */
    val interceptorActive: StateFlow<Boolean> = interceptorSeen.asStateFlow()

    fun markInterceptorActive() {
        interceptorSeen.value = true
    }

    /** Records a call that has just been sent and returns its id. */
    fun begin(call: HttpCall): Long {
        val before = state.getAndUpdate { s ->
            s.copy(calls = trimmed((listOf(call.copy(id = s.nextId)) + s.calls).take(capacity)), nextId = s.nextId + 1, total = s.total + 1)
        }
        return before.nextId
    }

    /** Changes a call, for example when its response arrives. Ignored if the call has already scrolled out. */
    fun update(id: Long, change: (HttpCall) -> HttpCall) {
        state.update { s -> s.copy(calls = trimmed(s.calls.map { if (it.id == id) change(it) else it })) }
    }

    fun clear() {
        state.update { it.copy(calls = emptyList()) }
    }
}

/** The one store the Tracewell interceptor writes to and the Network tab reads from. */
object NetworkCapture {
    val store = NetworkStore()
}
