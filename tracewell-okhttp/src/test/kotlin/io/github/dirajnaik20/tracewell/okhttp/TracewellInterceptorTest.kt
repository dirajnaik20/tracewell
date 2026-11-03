package io.github.dirajnaik20.tracewell.okhttp

import io.github.dirajnaik20.tracewell.net.CallState
import io.github.dirajnaik20.tracewell.net.NetworkCapture
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okio.Buffer
import org.junit.After
import org.junit.Before
import org.junit.Test
import java.io.IOException
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class TracewellInterceptorTest {
    private lateinit var server: MockWebServer
    private lateinit var client: OkHttpClient
    private val store = NetworkCapture.store

    @Before
    fun setUp() {
        store.clear()
        server = MockWebServer().also { it.start() }
        client = OkHttpClient.Builder().addInterceptor(TracewellInterceptor(maxBodyBytes = 1_000)).build()
    }

    @After
    fun tearDown() {
        server.shutdown()
    }

    private fun get(path: String) = client.newCall(Request.Builder().url(server.url(path)).build()).execute()

    @Test
    fun recordsASuccessfulCallAndLeavesTheResponseReadable() {
        server.enqueue(MockResponse().setBody("""{"ok":true}""").addHeader("Content-Type", "application/json").addHeader("x-request-id", "r1"))
        val response = get("/v1/leads?page=2")
        assertEquals("""{"ok":true}""", response.body!!.string()) // the app still gets its body
        val call = store.snapshot.single()
        assertEquals("GET", call.method)
        assertEquals("/v1/leads?page=2", call.path)
        assertEquals(CallState.Done, call.state)
        assertEquals(200, call.statusCode)
        assertEquals("""{"ok":true}""", call.responseBody!!.text)
        assertEquals(11, call.responseBody!!.sizeBytes)
        assertTrue(call.responseHeaders.any { it.name == "x-request-id" && it.value == "r1" })
        assertNotNull(call.durationMillis)
        assertNotNull(call.protocol)
        assertFalse(call.isFailure)
    }

    @Test
    fun recordsARequestBodyAndItsHeaders() {
        server.enqueue(MockResponse().setBody("{}"))
        val body = """{"user":"a"}""".toRequestBody("application/json".toMediaType())
        client.newCall(Request.Builder().url(server.url("/login")).header("Authorization", "Bearer abc").post(body).build()).execute().close()
        val call = store.snapshot.single()
        assertEquals("POST", call.method)
        assertEquals("""{"user":"a"}""", call.requestBody!!.text)
        assertTrue(call.requestHeaders.any { it.name == "Authorization" })
        assertEquals("""{"user":"a"}""", server.takeRequest().body.readUtf8()) // the server still got the body
    }

    @Test
    fun anErrorStatusCountsAsAFailure() {
        server.enqueue(MockResponse().setResponseCode(401).setBody("""{"error":"TOKEN_EXPIRED"}"""))
        get("/auth/refresh").close()
        val call = store.snapshot.single()
        assertEquals(401, call.statusCode)
        assertTrue(call.isFailure)
        assertEquals(CallState.Done, call.state)
    }

    @Test
    fun aConnectionFailureIsRecordedAndStillThrownToTheApp() {
        val url = server.url("/x")
        server.shutdown()
        assertFailsWith<IOException> { client.newCall(Request.Builder().url(url).build()).execute() }
        val call = store.snapshot.single()
        assertEquals(CallState.Failed, call.state)
        assertNull(call.statusCode)
        assertTrue(call.error!!.contains("Exception"))
        assertTrue(call.isFailure)
    }

    @Test
    fun longBodiesAreCutButTheirRealSizeIsKept() {
        server.enqueue(MockResponse().setBody("a".repeat(5_000)).addHeader("Content-Type", "text/plain"))
        val response = get("/big")
        assertEquals(5_000, response.body!!.string().length) // the app still gets all of it
        val body = store.snapshot.single().responseBody!!
        assertEquals(5_000, body.sizeBytes)
        assertTrue(body.truncated)
        assertEquals(1_000, body.text!!.length)
    }

    @Test
    fun binaryBodiesAreNotShownAsText() {
        server.enqueue(MockResponse().setBody(Buffer().write(byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A, 0, 0, 0, 1))).addHeader("Content-Type", "image/png"))
        get("/logo.png").close()
        val body = store.snapshot.single().responseBody!!
        assertNull(body.text)
        assertEquals(12, body.sizeBytes)
    }

    @Test
    fun creatingTheInterceptorMarksCaptureAsSetUp() {
        assertTrue(store.interceptorActive.value)
    }

    @Test
    fun showsRequestHeadersThatLaterInterceptorsAdd() {
        // Like the real app: the headers are added by interceptors that run AFTER Tracewell's.
        val later = Interceptor { chain ->
            chain.proceed(chain.request().newBuilder().header("Authorization", "Bearer abc").header("X-Client", "demo").build())
        }
        val withLater = OkHttpClient.Builder().addInterceptor(TracewellInterceptor()).addInterceptor(later).build()
        server.enqueue(MockResponse().setBody("{}"))
        withLater.newCall(Request.Builder().url(server.url("/leads")).build()).execute().close()
        val names = store.snapshot.single().requestHeaders.map { it.name.lowercase() }
        assertTrue("authorization" in names, "headers added by later interceptors are missing: $names")
        assertTrue("x-client" in names)
    }

    @Test
    fun showsTheHeadersOkHttpAddsItselfToo() {
        server.enqueue(MockResponse().setBody("{}"))
        get("/plain").close()
        val names = store.snapshot.single().requestHeaders.map { it.name.lowercase() }
        assertTrue("user-agent" in names, "expected the headers that went on the wire, got $names")
        assertTrue("host" in names)
    }

    @Test
    fun showsTheContentTypeOfAPostBody() {
        server.enqueue(MockResponse().setBody("{}"))
        val body = """{"a":1}""".toRequestBody("application/json; charset=utf-8".toMediaType())
        client.newCall(Request.Builder().url(server.url("/x")).post(body).build()).execute().close()
        val headers = store.snapshot.single().requestHeaders
        assertTrue(headers.any { it.name.equals("Content-Type", true) && it.value.startsWith("application/json") })
    }

    @Test
    fun aFailedCallStillShowsTheHeadersItHad() {
        val url = server.url("/x")
        server.shutdown()
        val withHeader = OkHttpClient.Builder().addInterceptor(TracewellInterceptor()).build()
        assertFailsWith<IOException> { withHeader.newCall(Request.Builder().url(url).header("X-Demo", "1").build()).execute() }
        assertTrue(store.snapshot.single().requestHeaders.any { it.name == "X-Demo" })
    }
}
