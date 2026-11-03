package io.github.dirajnaik20.tracewell

import io.github.dirajnaik20.tracewell.core.LogEvent
import io.github.dirajnaik20.tracewell.core.LogLevel
import io.github.dirajnaik20.tracewell.engine.ChangeKind
import io.github.dirajnaik20.tracewell.engine.DbChange
import io.github.dirajnaik20.tracewell.net.CallState
import io.github.dirajnaik20.tracewell.net.HttpBody
import io.github.dirajnaik20.tracewell.net.HttpCall
import io.github.dirajnaik20.tracewell.net.HttpHeader
import io.github.dirajnaik20.tracewell.net.JsonRow
import io.github.dirajnaik20.tracewell.net.JsonValue
import io.github.dirajnaik20.tracewell.net.NetworkQuery
import io.github.dirajnaik20.tracewell.net.NetworkStats
import io.github.dirajnaik20.tracewell.net.NetworkStore
import io.github.dirajnaik20.tracewell.net.StatusGroup
import io.github.dirajnaik20.tracewell.net.aroundCall
import io.github.dirajnaik20.tracewell.net.explanation
import io.github.dirajnaik20.tracewell.net.containerPaths
import io.github.dirajnaik20.tracewell.net.decodeForm
import io.github.dirajnaik20.tracewell.net.describeJson
import io.github.dirajnaik20.tracewell.net.flattenJson
import io.github.dirajnaik20.tracewell.net.looksLikeJson
import io.github.dirajnaik20.tracewell.net.prettyPrintLenient
import io.github.dirajnaik20.tracewell.net.isSensitiveHeader
import io.github.dirajnaik20.tracewell.net.parseJson
import io.github.dirajnaik20.tracewell.net.prettyJson
import io.github.dirajnaik20.tracewell.net.statusLabel
import io.github.dirajnaik20.tracewell.net.toCurl
import io.github.dirajnaik20.tracewell.net.toPrompt
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class NetworkToolsTest {
    private fun call(
        url: String = "https://api.example.com/v1/leads?page=2", method: String = "GET", code: Int? = 200,
        state: CallState = if (code == null) CallState.Failed else CallState.Done, start: Long = 1_000, ms: Long? = 100,
        error: String? = null, body: String? = null,
    ) = HttpCall(
        id = 1, startMillis = start, method = method, url = url, state = state, durationMillis = ms, statusCode = code, error = error,
        responseBody = body?.let { HttpBody(it, it.length.toLong(), "application/json") },
    )

    @Test
    fun splitsHostAndPathFromAUrl() {
        val c = call("https://api.example.com/v1/leads?page=2")
        assertEquals("api.example.com", c.host)
        assertEquals("/v1/leads?page=2", c.path)
        assertEquals("/", call("https://example.com").path)
        assertEquals("/?q=1", call("https://example.com?q=1").path)
        assertEquals("example.com:8080", call("http://example.com:8080/x").host)
    }

    @Test
    fun storeKeepsNewestFirstAndAtMostItsCapacity() {
        val store = NetworkStore(capacity = 3)
        val ids = (1..5).map { store.begin(call(url = "https://h/$it")) }
        assertEquals(listOf(1L, 2L, 3L, 4L, 5L), ids)
        assertEquals(listOf("https://h/5", "https://h/4", "https://h/3"), store.snapshot.map { it.url })
        assertEquals(5, store.totalSeen)
    }

    @Test
    fun storeUpdatesOneCallAndIgnoresOnesThatScrolledOut() {
        val store = NetworkStore(capacity = 2)
        val first = store.begin(call(code = null, state = CallState.Pending))
        store.begin(call()); store.begin(call())
        store.update(first) { it.copy(statusCode = 500) } // already pushed out: nothing happens
        assertEquals(2, store.snapshot.size)
        val last = store.snapshot.first().id
        store.update(last) { it.copy(statusCode = 404) }
        assertEquals(404, store.snapshot.first().statusCode)
    }

    @Test
    fun labelsStatusesInWords() {
        assertEquals("200 OK", call(code = 200).statusLabel())
        assertEquals("401 Unauthorized", call(code = 401).statusLabel())
        assertEquals("504 Gateway Timeout", call(code = 504).statusLabel())
        assertEquals("418 Client Error", call(code = 418).statusLabel())
        assertEquals("Failed", call(code = null).statusLabel())
        assertEquals("Pending", call(code = null, state = CallState.Pending).statusLabel())
    }

    @Test
    fun explainsCommonFailuresInPlainWords() {
        assertTrue(call(code = 401).explanation()!!.headline.contains("login"))
        assertTrue(call(code = 503).explanation()!!.headline.contains("server"))
        assertNull(call(code = 200).explanation())
        assertTrue(call(code = null, error = "java.net.SocketTimeoutException: timeout").explanation()!!.headline.contains("too long"))
        assertTrue(call(code = null, error = "java.net.UnknownHostException: x").explanation()!!.headline.contains("reach"))
        assertTrue(call(code = null, error = "javax.net.ssl.SSLHandshakeException").explanation()!!.headline.contains("secure"))
    }

    @Test
    fun masksCredentialHeaders() {
        listOf("Authorization", "Set-Cookie", "X-Api-Key", "x-auth-token", "Cookie").forEach { assertTrue(isSensitiveHeader(it), it) }
        listOf("Content-Type", "Accept", "x-request-id", "Date").forEach { assertFalse(isSensitiveHeader(it), it) }
    }

    @Test
    fun buildsACurlCommandThatQuotesSafely() {
        val c = call(method = "POST", url = "https://api.example.com/login").copy(
            requestHeaders = listOf(HttpHeader("Content-Type", "application/json"), HttpHeader("Host", "ignored"), HttpHeader("Content-Length", "9")),
            requestBody = HttpBody("{\"a\":\"it's\"}", 12, "application/json"),
        )
        val curl = c.toCurl()
        assertTrue(curl.startsWith("curl -X POST 'https://api.example.com/login'"))
        assertTrue("-H 'Content-Type: application/json'" in curl)
        assertFalse("ignored" in curl)
        assertFalse("Content-Length" in curl)
        assertTrue("--data-raw '{\"a\":\"it'\\''s\"}'" in curl)
        assertFalse(call().toCurl().contains("-X"))
    }

    @Test
    fun theAiPromptMasksCredentialsAndIncludesContext() {
        val c = call(code = 401).copy(requestHeaders = listOf(HttpHeader("Authorization", "Bearer secret-token")))
        val prompt = c.toPrompt(listOf(LogEvent(1_050, LogLevel.Error, "Auth", "refresh failed")), listOf(DbChange(1_060, "users", ChangeKind.Updated, "users.role mutated")))
        assertFalse("secret-token" in prompt)
        assertTrue("Authorization: ••••" in prompt)
        assertTrue("401 Unauthorized" in prompt)
        assertTrue("refresh failed" in prompt)
        assertTrue("users.role mutated" in prompt)
    }

    @Test
    fun findsWhatHappenedWhileACallWasInFlight() {
        val c = call(start = 1_000, ms = 400)
        val logs = listOf(LogEvent(500, LogLevel.Info, "A", "before"), LogEvent(1_200, LogLevel.Info, "A", "during"), LogEvent(1_600, LogLevel.Info, "A", "slightly after"), LogEvent(5_000, LogLevel.Info, "A", "later"))
        val changes = listOf(DbChange(1_300, "t", ChangeKind.Added, "Row added to t"), DbChange(9_000, "t", ChangeKind.Added, "late"))
        val around = aroundCall(c, logs, changes)
        assertEquals(listOf("during", "slightly after"), around.logs.map { it.message })
        assertEquals(listOf("Row added to t"), around.changes.map { it.summary })
        assertTrue(aroundCall(c, emptyList(), emptyList()).isEmpty)
    }

    @Test
    fun filtersTheListByMethodStatusAndText() {
        val a = call(url = "https://h/leads", method = "GET", code = 200)
        val b = call(url = "https://h/login", method = "POST", code = 401, body = "{\"error\":\"TOKEN_EXPIRED\"}")
        val c = call(url = "https://h/x", method = "GET", code = null)
        assertEquals(listOf(b), listOf(a, b, c).filter(NetworkQuery(method = "POST")::accepts))
        assertEquals(listOf(b), listOf(a, b, c).filter(NetworkQuery(status = StatusGroup.ClientError)::accepts))
        assertEquals(listOf(c), listOf(a, b, c).filter(NetworkQuery(status = StatusGroup.Failed)::accepts))
        assertEquals(listOf(b), listOf(a, b, c).filter(NetworkQuery(text = "token_expired")::accepts))
        assertEquals(listOf(a), listOf(a, b, c).filter(NetworkQuery(text = "LEADS")::accepts))
    }

    @Test
    fun summarisesTheCalls() {
        val calls = listOf(call(ms = 100), call(ms = 300), call(code = 500, ms = 200), call(code = null, state = CallState.Pending, ms = null))
        val s = NetworkStats.of(calls)
        assertEquals(4, s.total)
        assertEquals(1, s.failed)
        assertEquals(200L, s.averageMillis)
        assertEquals(3, s.recentDurations.size)
        assertNull(NetworkStats.of(emptyList()).averageMillis)
    }

    @Test
    fun readsJsonIncludingEscapesAndNesting() {
        val v = parseJson("""{"a":[1,2.5,true,null],"s":"x\"y\u0041\n","o":{}}""")
        val obj = assertNotNull(v) as JsonValue.Obj
        assertEquals(3, obj.fields.size)
        assertEquals(JsonValue.Str("x\"yA\n"), obj.fields[1].second)
        assertEquals(JsonValue.Obj(emptyList()), obj.fields[2].second)
    }

    @Test
    fun rejectsInvalidJson() {
        listOf("", "{", "[1,]", "{\"a\":}", "nope", "{\"a\":1} extra", "[1 2]").forEach { assertNull(parseJson(it), it) }
    }

    @Test
    fun treeRowsCanBeFolded() {
        val root = parseJson("""{"error":{"code":"X","details":{"realm":"r"}},"ok":false}""")!!
        val open = flattenJson(root, emptySet())
        assertEquals("{", open.first().text)
        assertTrue(open.any { it.key == "realm" })
        val folded = flattenJson(root, setOf("/error"))
        assertFalse(folded.any { it.key == "realm" })
        val row = folded.first { it.key == "error" }
        assertTrue(row.foldable && row.folded)
        // A folded object says what is inside it, so a list of folded items stays readable.
        assertEquals("""{ "code": "X" · +1 more }""", row.text.removeSuffix(","))
        assertEquals(JsonRow.Kind.Bool, folded.first { it.key == "ok" }.kind)
    }

    @Test
    fun prettyPrintsWithTwoSpaceIndent() {
        val pretty = prettyJson(parseJson("""{"a":[1,2],"b":"c"}""")!!)
        assertEquals("{\n  \"a\": [\n    1,\n    2\n  ],\n  \"b\": \"c\"\n}", pretty)
    }

    @Test
    fun formatsMinifiedJsonOneValuePerLine() {
        val pretty = prettyPrintLenient("""{"a":1,"b":[true,null],"c":{"d":"x"}}""")
        val expected = listOf(
            "{",
            "  \"a\": 1,",
            "  \"b\": [",
            "    true,",
            "    null",
            "  ],",
            "  \"c\": {",
            "    \"d\": \"x\"",
            "  }",
            "}",
        ).joinToString("\n")
        assertEquals(expected, pretty)
    }

    @Test
    fun formattingLeavesStringsExactlyAsTheyAre() {
        val tricky = """{"s":"a, b: {c} [d] \"quoted\" \\ end","n":1}"""
        val pretty = prettyPrintLenient(tricky)
        assertTrue("""  "s": "a, b: {c} [d] \"quoted\" \\ end",""" in pretty, pretty)
        assertEquals(pretty, prettyPrintLenient(pretty)) // formatting twice changes nothing
    }

    @Test
    fun formatsJsonThatWasCutOff() {
        // A big response cut at the size limit is not valid JSON, but should still read as lines, not as one long line.
        val cut = """{"items":[{"id":1,"name":"first"},{"id":2,"name":"sec"""
        assertNull(parseJson(cut))
        assertTrue(looksLikeJson(cut))
        val pretty = prettyPrintLenient(cut)
        assertTrue(pretty.lines().size > 6, pretty)
        assertTrue(""""name": "sec""" in pretty)
    }

    @Test
    fun keepsEmptyContainersOnOneLine() {
        assertEquals("{\n  \"a\": {},\n  \"b\": []\n}", prettyPrintLenient("""{"a": { }, "b":[ ]}"""))
    }

    @Test
    fun aBigListOpensFoldedWithPreviewsOfEachItem() {
        val doc = parseJson("""[{"id":1,"name":"Ann","email":"a@x.io","tags":["x"]},{"id":2,"name":"Bob","email":"b@x.io","tags":[]}]""")!!
        val paths = containerPaths(doc, minDepth = 1)
        assertEquals(setOf("/0", "/0/tags", "/1"), paths) // empty containers have nothing to fold
        val rows = flattenJson(doc, paths)
        assertEquals(4, rows.size) // the opening bracket, both items folded to one line each, the closing bracket
        assertEquals("""{ "id": 1, "name": "Ann", "email": "a@x.io" · +1 more },""", rows[1].text)
        assertEquals("""{ "id": 2, "name": "Bob", "email": "b@x.io" · +1 more }""", rows[2].text)
        assertEquals("Array · 2 items", describeJson(doc))
        assertEquals("Object · 1 key", describeJson(parseJson("""{"a":1}""")!!))
    }

    @Test
    fun decodesFormBodies() {
        assertEquals(listOf("user" to "ann lee", "q" to "a&b=c", "empty" to ""), decodeForm("user=ann+lee&q=a%26b%3Dc&empty="))
        assertEquals(listOf("name" to "é"), decodeForm("name=%C3%A9"))
    }

    @Test
    fun theStoreDropsTheOldestCallsOnceBodiesHoldTooMuchText() {
        val store = NetworkStore(capacity = 100, maxTextChars = 1_000)
        repeat(5) { i -> store.begin(call(url = "https://h/$i", body = "x".repeat(400))) }
        // 400 characters each: only two fit within 1,000.
        assertEquals(listOf("https://h/4", "https://h/3"), store.snapshot.map { it.url })
        store.begin(call(url = "https://h/huge", body = "y".repeat(5_000)))
        assertEquals(listOf("https://h/huge"), store.snapshot.map { it.url }) // a single oversized call is still kept
    }
}
