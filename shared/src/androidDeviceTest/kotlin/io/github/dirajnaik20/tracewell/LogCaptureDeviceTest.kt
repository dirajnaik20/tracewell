package io.github.dirajnaik20.tracewell

import android.util.Log
import androidx.test.platform.app.InstrumentationRegistry
import io.github.dirajnaik20.tracewell.capture.AndroidCrashStore
import io.github.dirajnaik20.tracewell.capture.LogcatSource
import io.github.dirajnaik20.tracewell.core.LogLevel
import io.github.dirajnaik20.tracewell.core.CrashSummarizer
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import java.util.UUID
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Runs on the phone: real logcat for our own process, and a real crash file. */
class LogCaptureDeviceTest {
    private val context get() = InstrumentationRegistry.getInstrumentation().targetContext

    @Test
    fun readsOurOwnLogLinesFromLogcat() = runBlocking {
        val marker = "tracewell-test-${UUID.randomUUID()}"
        Log.w("TracewellTest", marker)
        // logcat replays recent history first, so a line logged before collecting is still found.
        val event = withTimeout(10_000) { LogcatSource().events(0).first { it.message.contains(marker) } }
        assertEquals(LogLevel.Warning, event.level)
        assertEquals("TracewellTest", event.tag)
    }

    @Test
    fun newLinesArriveWhileCollecting() = runBlocking {
        val marker = "tracewell-live-${UUID.randomUUID()}"
        val found = async {
            withTimeout(10_000) { LogcatSource().events(System.currentTimeMillis()).first { it.message.contains(marker) } }
        }
        delay(1_500) // let logcat start before the line is written
        Log.i("TracewellTest", marker)
        assertEquals(LogLevel.Info, found.await().level)
    }

    @Test
    fun crashFileRoundTripsAndClears() {
        val store = AndroidCrashStore(context)
        store.clear()
        assertNull(store.last())

        store.record(NullPointerException("Attempt to invoke virtual method on a null object reference"), nowMillis = 1234)
        val crash = store.last()!!
        assertEquals("java.lang.NullPointerException", crash.exceptionType)
        assertEquals(1234, crash.timeMillis)
        assertTrue(crash.location.contains("LogCaptureDeviceTest.kt"), crash.location)
        assertTrue(crash.stackTrace.first().startsWith("java.lang.NullPointerException"))
        assertTrue(CrashSummarizer.summarize(crash).matchedRule, "a real NullPointerException gets a plain-language rule")

        store.clear()
        assertNull(store.last())
    }
}
