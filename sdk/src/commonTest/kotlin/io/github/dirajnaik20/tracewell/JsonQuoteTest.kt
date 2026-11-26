package io.github.dirajnaik20.tracewell

import io.github.dirajnaik20.tracewell.net.JsonValue
import io.github.dirajnaik20.tracewell.net.jsonQuote
import io.github.dirajnaik20.tracewell.net.parseJson
import kotlin.test.Test
import kotlin.test.assertEquals

class JsonQuoteTest {
    @Test
    fun roundTripsQuotesBackslashesControlsEmojiAndSeparators() {
        val value = "\"\\\n\t\r\b\u000C\u0000😀\u2028\u2029"
        val quoted = jsonQuote(value)
        assertEquals("\"\\\"\\\\\\n\\t\\r\\b\\f\\u0000😀\\u2028\\u2029\"", quoted)
        assertEquals(JsonValue.Str(value), parseJson(quoted))
    }
}
