package io.github.dirajnaik20.tracewell.android

import io.github.dirajnaik20.tracewell.core.AiAnswerParser
import io.github.dirajnaik20.tracewell.core.AiExplainer
import io.github.dirajnaik20.tracewell.core.AiFailure
import io.github.dirajnaik20.tracewell.core.AiPrompt
import io.github.dirajnaik20.tracewell.core.AiResult
import io.github.dirajnaik20.tracewell.net.JsonValue
import io.github.dirajnaik20.tracewell.net.jsonQuote
import io.github.dirajnaik20.tracewell.net.parseJson
import java.net.ConnectException
import java.net.HttpURLConnection
import java.net.NoRouteToHostException
import java.net.SocketTimeoutException
import java.net.URI
import java.net.UnknownHostException
import kotlin.coroutines.EmptyCoroutineContext
import kotlin.coroutines.resume
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext

internal const val DEFAULT_GROQ_MODEL = "openai/gpt-oss-120b"
internal const val DEFAULT_AI_BASE_URL = "https://api.groq.com/openai/v1"

/** `<base>/chat/completions`, for Groq by default or any other OpenAI-compatible API. */
internal fun completionsUrl(baseUrl: String?): String =
    (baseUrl?.trim()?.takeIf { it.isNotEmpty() } ?: DEFAULT_AI_BASE_URL).trimEnd('/') + "/chat/completions"

/**
 * Explains crashes through an OpenAI-compatible Chat Completions API: Groq unless [baseUrl] says
 * otherwise. Groq-only request options are sent only to Groq.
 */
internal class GroqExplainer(
    private val key: () -> String?,
    private val model: () -> String?,
    private val baseUrl: () -> String? = { null },
    private val storeKey: (String?) -> Unit = {},
) : AiExplainer {
    override fun saveKey(key: String?) = storeKey(key?.trim()?.takeIf { it.isNotEmpty() })

    override val modelLabel: String?
        get() = if (key().isNullOrBlank()) null else formatModelLabel(model() ?: DEFAULT_GROQ_MODEL)

    override suspend fun explain(prompt: String): AiResult = try {
        val apiKey = key()?.trim()
        if (apiKey.isNullOrEmpty()) {
            AiResult.Failed(AiFailure.NotConfigured)
        } else {
            withContext(Dispatchers.IO) {
                val url = completionsUrl(baseUrl())
                val body = buildRequestJson(model() ?: DEFAULT_GROQ_MODEL, AiPrompt.SYSTEM, prompt, isGroq(url))
                request(url, apiKey, body.toByteArray(Charsets.UTF_8))
            }
        }
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        currentCoroutineContext().ensureActive()
        when (e) {
            is UnknownHostException, is ConnectException, is NoRouteToHostException -> AiResult.Failed(AiFailure.NoNetwork)
            is SocketTimeoutException -> AiResult.Failed(AiFailure.Busy)
            is SecurityException -> AiResult.Failed(AiFailure.Other, "The app needs the INTERNET permission.")
            is IllegalArgumentException, is java.net.MalformedURLException ->
                AiResult.Failed(AiFailure.Other, "The AI base URL isn't a valid web address.")
            else -> AiResult.Failed(AiFailure.Other)
        }
    }

    private suspend fun request(url: String, apiKey: String, body: ByteArray): AiResult =
        suspendCancellableCoroutine { continuation ->
            val connection = URI.create(url).toURL().openConnection() as HttpURLConnection
            try {
                connection.requestMethod = "POST"
                connection.instanceFollowRedirects = false
                connection.connectTimeout = 15_000
                connection.readTimeout = 60_000
                connection.doOutput = true
                connection.setFixedLengthStreamingMode(body.size)
                connection.setRequestProperty("Authorization", "Bearer $apiKey")
                connection.setRequestProperty("Content-Type", "application/json")

                continuation.invokeOnCancellation {
                    // A caller can cancel from the UI. Close the blocking connection off that thread.
                    Dispatchers.IO.dispatch(EmptyCoroutineContext, Runnable { connection.disconnectQuietly() })
                }
                if (continuation.isActive) {
                    connection.outputStream.use { it.write(body) }
                    val status = connection.responseCode
                    val stream = if (status in 200..299) connection.inputStream else connection.errorStream
                    val response = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
                    continuation.resume(parseResponse(status, response))
                }
            } finally {
                connection.disconnectQuietly()
            }
        }

    private fun HttpURLConnection.disconnectQuietly() {
        try {
            disconnect()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            // Cleanup should never mask the request's result.
        }
    }
}

internal fun isGroq(url: String): Boolean = URI.create(url).host?.endsWith("groq.com") == true

internal fun buildRequestJson(model: String, system: String, prompt: String, groq: Boolean = true): String = buildString {
    append("{\"model\":${jsonQuote(model)},\"messages\":[")
    append("{\"role\":\"system\",\"content\":${jsonQuote(system)}},")
    append("{\"role\":\"user\",\"content\":${jsonQuote(prompt)}}],")
    append("\"max_completion_tokens\":4096,\"temperature\":0.2")
    if (groq && model.startsWith("openai/gpt-oss")) {
        append(",\"reasoning_effort\":\"medium\",\"include_reasoning\":false")
    }
    append('}')
}

internal fun parseResponse(httpCode: Int, body: String): AiResult {
    val response = parseJson(body) as? JsonValue.Obj
    if (httpCode in 200..299) {
        val choice = (response?.field("choices") as? JsonValue.Arr)?.items?.firstOrNull() as? JsonValue.Obj
        val message = choice?.field("message") as? JsonValue.Obj
        val content = (message?.field("content") as? JsonValue.Str)?.value
        return if (content.isNullOrBlank()) {
            AiResult.Failed(AiFailure.Other, "The model returned no answer.")
        } else {
            AiAnswerParser.parse(content)
        }
    }

    val error = response?.field("error") as? JsonValue.Obj
    val detail = (error?.field("message") as? JsonValue.Str)?.value
    val reason = when (httpCode) {
        401, 403 -> AiFailure.KeyRefused
        429, 498, 500, 502, 503 -> AiFailure.Busy
        else -> AiFailure.Other
    }
    return AiResult.Failed(reason, detail)
}

private fun JsonValue.Obj.field(name: String): JsonValue? = fields.firstOrNull { it.first == name }?.second

internal fun formatModelLabel(model: String): String {
    val name = model.substringAfterLast('/')
    if (name.startsWith("gpt-oss-")) return "GPT-OSS ${name.removePrefix("gpt-oss-").uppercase()}"
    val shortName = if (name.startsWith("llama-")) name.removeSuffix("-versatile").removeSuffix("-instant") else name
    return shortName.split('-').joinToString(" ") { part ->
        if (part.firstOrNull()?.isDigit() == true) part.uppercase() else part.replaceFirstChar { it.titlecase() }
    }
}
