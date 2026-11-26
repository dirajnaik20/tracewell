package io.github.dirajnaik20.tracewell.android

import io.github.dirajnaik20.tracewell.core.AiFailure
import io.github.dirajnaik20.tracewell.core.AiResult
import io.github.dirajnaik20.tracewell.net.JsonValue
import io.github.dirajnaik20.tracewell.net.jsonQuote
import io.github.dirajnaik20.tracewell.net.parseJson
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

class GroqExplainerTest {
    private val answerText = "LIKELY CAUSE: Empty cart\nWHERE TO LOOK:\nCart.kt:42  total()\nSUGGESTED FIX: Load the cart first."
    private val answer = AiResult.Answer("Empty cart", listOf("Cart.kt:42  total()"), "Load the cart first.")

    @Test
    fun requestQuotesTheModelAndMessagesAndUsesTheCompletionTokenLimit() {
        val model = "vendor/model\"x"
        val system = "System\nmessage"
        val prompt = "Logging \"quotes\" and \\ backslashes"
        val request = fields(parseJson(buildRequestJson(model, system, prompt)))
        assertEquals(JsonValue.Str(model), request["model"])
        assertEquals(JsonValue.Num("4096"), request["max_completion_tokens"])
        assertEquals(JsonValue.Num("0.2"), request["temperature"])
        assertFalse("max_tokens" in request)
        assertFalse("reasoning_format" in request)
        assertEquals(
            listOf("system" to system, "user" to prompt),
            assertIs<JsonValue.Arr>(request["messages"]).items.map { item ->
                val message = fields(item)
                assertIs<JsonValue.Str>(message["role"]).value to assertIs<JsonValue.Str>(message["content"]).value
            },
        )
    }

    @Test
    fun reasoningFieldsAreSentOnlyForGptOss() {
        for (model in listOf("openai/gpt-oss-20b", "openai/gpt-oss-120b")) {
            val request = fields(parseJson(buildRequestJson(model, "s", "u")))
            assertEquals(JsonValue.Str("medium"), request["reasoning_effort"])
            assertEquals(JsonValue.Bool(false), request["include_reasoning"])
            assertFalse("reasoning_format" in request)
        }

        val request = fields(parseJson(buildRequestJson("llama-3.3-70b-versatile", "s", "u")))
        assertFalse("reasoning_effort" in request)
        assertFalse("include_reasoning" in request)
        assertFalse("reasoning_format" in request)
    }

    @Test
    fun readsMessageContentAndIgnoresReasoningEvenWhenTheCompletionReachedItsLimit() {
        for (finishReason in listOf("stop", "length")) {
            assertEquals(answer, parseResponse(200, completion(answerText, finishReason)))
        }
    }

    @Test
    fun emptyMissingAndInvalidContentReportNoAnswer() {
        val missingAnswer = AiResult.Failed(AiFailure.Other, "The model returned no answer.")
        for (body in listOf(completion(""), completion(" \n "), "{}", "not json")) {
            assertEquals(missingAnswer, parseResponse(200, body))
        }
    }

    @Test
    fun mapsHttpFailuresAndCarriesTheErrorMessage() {
        val expected = mapOf(
            400 to AiFailure.Other,
            401 to AiFailure.KeyRefused,
            403 to AiFailure.KeyRefused,
            404 to AiFailure.Other,
            413 to AiFailure.Other,
            422 to AiFailure.Other,
            429 to AiFailure.Busy,
            498 to AiFailure.Busy,
            500 to AiFailure.Busy,
            502 to AiFailure.Busy,
            503 to AiFailure.Busy,
            504 to AiFailure.Other,
        )
        val body = """{"error":{"message":"Request failed","type":"test_error"}}"""
        for ((code, reason) in expected) {
            assertEquals(AiResult.Failed(reason, "Request failed"), parseResponse(code, body), "HTTP $code")
        }
        assertEquals(AiResult.Failed(AiFailure.Busy), parseResponse(503, ""))
    }

    @Test
    fun modelLabelsAreReadableAndReflectTheCurrentConfig() {
        var key: String? = " "
        var model: String? = null
        val explainer = GroqExplainer(key = { key }, model = { model })
        assertNull(explainer.modelLabel)
        key = "fake-key"
        assertEquals("GPT-OSS 120B", explainer.modelLabel)
        model = "openai/gpt-oss-20b"
        assertEquals("GPT-OSS 20B", explainer.modelLabel)
        model = "llama-3.3-70b-versatile"
        assertEquals("Llama 3.3 70B", explainer.modelLabel)
    }

    @Test
    fun baseUrlDefaultsToGroqAndAcceptsOtherOpenAiCompatibleApis() {
        val groq = "https://api.groq.com/openai/v1/chat/completions"
        assertEquals(groq, completionsUrl(null))
        assertEquals(groq, completionsUrl("  "))
        assertEquals("https://api.openai.com/v1/chat/completions", completionsUrl(" https://api.openai.com/v1/ "))
        assertEquals("http://10.0.2.2:11434/v1/chat/completions", completionsUrl("http://10.0.2.2:11434/v1"))
        assertTrue(isGroq(groq))
        assertFalse(isGroq("https://api.openai.com/v1/chat/completions"))
    }

    @Test
    fun groqOnlyOptionsAreNotSentToOtherApis() {
        val request = fields(parseJson(buildRequestJson("openai/gpt-oss-120b", "System", "Prompt", groq = false)))
        assertFalse("reasoning_effort" in request)
        assertFalse("include_reasoning" in request)
        assertEquals(JsonValue.Str("openai/gpt-oss-120b"), request["model"])
    }

    @Test
    fun aKeyTypedOnThePhoneIsTrimmedAndBlankRemovesIt() {
        val saved = mutableListOf<String?>()
        val explainer = GroqExplainer(key = { null }, model = { null }, storeKey = { saved += it })
        explainer.saveKey("  gsk_abc ")
        explainer.saveKey("   ")
        explainer.saveKey(null)
        assertEquals(listOf("gsk_abc", null, null), saved)
    }

    private fun fields(value: JsonValue?) = assertIs<JsonValue.Obj>(value).fields.toMap()

    private fun completion(content: String, finishReason: String = "stop"): String =
        """{"choices":[{"message":{"content":${jsonQuote(content)},"reasoning":"Ignore me"},"finish_reason":"$finishReason"}]}"""
}
