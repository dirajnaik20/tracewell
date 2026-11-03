package io.github.dirajnaik20.tracewell.okhttp

import io.github.dirajnaik20.tracewell.engine.currentTimeMillis
import io.github.dirajnaik20.tracewell.net.CallState
import io.github.dirajnaik20.tracewell.net.HttpBody
import io.github.dirajnaik20.tracewell.net.HttpCall
import io.github.dirajnaik20.tracewell.net.HttpHeader
import io.github.dirajnaik20.tracewell.net.NetworkCapture
import okhttp3.Headers
import okhttp3.Interceptor
import okhttp3.Request
import okhttp3.Response
import okio.Buffer
import java.nio.charset.Charset

/**
 * Records every call that passes through it so the Network tab can show them. Add it once, where the app adds its
 * other interceptors, in debug builds only:
 *
 * ```
 * OkHttpClient.Builder().addInterceptor(TracewellInterceptor())
 * ```
 *
 * Put it before any interceptor that encrypts or compresses bodies, so the bodies it sees are readable. It never
 * changes a request or a response, and anything that goes wrong while recording is swallowed.
 */
class TracewellInterceptor @JvmOverloads constructor(
    /** Longest body kept as text, in bytes. Longer ones are cut and flagged; their real size is still shown. */
    private val maxBodyBytes: Long = DEFAULT_MAX_BODY_BYTES,
) : Interceptor {

    init {
        NetworkCapture.store.markInterceptorActive()
    }

    override fun intercept(chain: Interceptor.Chain): Response {
        val request = chain.request()
        val store = NetworkCapture.store
        val id = try {
            store.begin(
                HttpCall(
                    id = 0, startMillis = currentTimeMillis(), method = request.method, url = request.url.toString(),
                    requestHeaders = request.headers.toList(), requestBody = readRequestBody(request),
                ),
            )
        } catch (e: Exception) {
            -1L
        }
        val startedAt = System.nanoTime()
        fun elapsedMillis() = (System.nanoTime() - startedAt) / 1_000_000

        val response = try {
            chain.proceed(request)
        } catch (e: Exception) {
            safely { store.update(id) { it.copy(state = CallState.Failed, durationMillis = elapsedMillis(), error = "${e.javaClass.name}: ${e.message}") } }
            throw e
        }
        safely {
            val body = readResponseBody(response)
            store.update(id) {
                it.copy(
                    state = CallState.Done, durationMillis = elapsedMillis(), statusCode = response.code, statusMessage = response.message,
                    protocol = response.protocol.toString(), responseHeaders = response.headers.toList(), responseBody = body,
                    // The request as it left the app. Interceptors that run after this one add headers (login token,
                    // client id) and OkHttp adds its own (Host, User-Agent), so the headers seen on the way in were incomplete.
                    requestHeaders = sentHeaders(request, response),
                )
            }
        }
        return response
    }

    /**
     * Headers the server received. [Response.networkResponse] holds the request that went on the wire; when the answer
     * came from the cache there was no network call, so the request as it left the app interceptors is the best there is.
     */
    private fun sentHeaders(original: Request, response: Response): List<HttpHeader> {
        val sent = response.networkResponse?.request ?: response.request
        val headers = sent.headers.toList()
        val contentType = original.body?.contentType()?.toString()
        return if (contentType != null && headers.none { it.name.equals("Content-Type", ignoreCase = true) }) {
            headers + HttpHeader("Content-Type", contentType)
        } else headers
    }

    private fun readRequestBody(request: Request): HttpBody? {
        val body = request.body ?: return null
        val type = body.contentType()
        val size = body.contentLength()
        // A body that can only be written once, or that is a two-way stream, must not be written twice.
        if (body.isOneShot() || body.isDuplex()) return HttpBody(null, size, type?.toString())
        val buffer = Buffer()
        body.writeTo(buffer)
        return toBody(buffer, type?.toString(), type?.charset(Charsets.UTF_8) ?: Charsets.UTF_8, total = buffer.size)
    }

    private fun readResponseBody(response: Response): HttpBody? {
        val body = response.body ?: return null
        val type = body.contentType()
        // A stream with no end (server-sent events) would block here until the app closes it.
        if (type?.subtype == "event-stream") return HttpBody(null, -1, type.toString())
        val total = body.contentLength()
        val peeked = response.peekBody(maxBodyBytes).source().use { it.readByteArray() }
        val buffer = Buffer().write(peeked)
        val knownTotal = if (total >= 0) total else peeked.size.toLong()
        return toBody(buffer, type?.toString(), type?.charset(Charsets.UTF_8) ?: Charsets.UTF_8, knownTotal)
    }

    private fun toBody(buffer: Buffer, contentType: String?, charset: Charset, total: Long): HttpBody {
        val truncated = total > buffer.size
        if (!looksLikeText(buffer)) return HttpBody(null, total, contentType, truncated)
        val text = buffer.clone().readString(charset)
        return HttpBody(text, total, contentType, truncated)
    }

    /** Text if the first bytes hold no control characters other than whitespace. Images and compressed data do. */
    private fun looksLikeText(buffer: Buffer): Boolean {
        val probe = buffer.clone().let { it.readByteArray(minOf(it.size, 64)) }
        return probe.none { b -> val c = b.toInt() and 0xFF; c < 0x20 && c != 9 && c != 10 && c != 13 }
    }

    private fun Headers.toList(): List<HttpHeader> = (0 until size).map { HttpHeader(name(it), value(it)) }

    private inline fun safely(block: () -> Unit) {
        try { block() } catch (e: Exception) { /* Recording must never break the app's own request. */ }
    }

    companion object {
        const val DEFAULT_MAX_BODY_BYTES: Long = 1024 * 1024
    }
}
