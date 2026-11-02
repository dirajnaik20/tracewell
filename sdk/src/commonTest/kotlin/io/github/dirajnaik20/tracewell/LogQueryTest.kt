package io.github.dirajnaik20.tracewell

import io.github.dirajnaik20.tracewell.core.LogEvent
import io.github.dirajnaik20.tracewell.core.LogFilter
import io.github.dirajnaik20.tracewell.core.LogLevel
import io.github.dirajnaik20.tracewell.core.LogQuery
import io.github.dirajnaik20.tracewell.core.SystemTags
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class LogQueryTest {
    private fun line(tag: String, level: LogLevel = LogLevel.Info, message: String = "m") = LogEvent(0, level, tag, message)

    @Test
    fun recognisesTheTagsARealAppProcessWritesThatAreAndroidItself() {
        // Taken from a cold start of a real debug app.
        listOf(
            "CameraManagerGlobal", "HWUI", "VRI[MainActivity]@646defe", "GraphicsEnvironment", "nativeloader",
            "CompatChangeReporter", "ApplicationLoaders", "ActivityThread", "inatorapp.debug", "InsetsSourceConsumer",
            "InputTransport", "InputMethodManager", "ImeTracker", "Choreographer", "libc", "VibratorInfo",
            "BLASTBufferQueue_Java", "BLASTBufferQueue", "ImeFocusController", "InputMethodManagerUtils",
            "NativeCustomFrequencyManager", "HardwareRenderer", "WindowOnBackDispatcher", "DecorView",
        ).forEach { assertTrue(SystemTags.isSystem(it), "$it should be a system tag") }
    }

    @Test
    fun neverHidesTheAppsOwnOrLibraryTags() {
        listOf(
            "RootBeer", "okhttp.OkHttpClient", "OkHttp", "FirebaseSessions", "FA", "IDS_TAG", "UserRepo", "SyncWorker",
            "System.out", "Timber", "MainActivity", "com.example.Thing", "Retrofit",
        ).forEach { assertFalse(SystemTags.isSystem(it), "$it should be shown") }
    }

    @Test
    fun anUnknownTagIsTreatedAsTheAppsOwn() {
        assertFalse(SystemTags.isSystem("SomethingNobodyHeardOf"))
    }

    @Test
    fun hidesSystemLinesByDefaultAndShowsThemWhenTheSwitchIsOff() {
        val q = LogQuery(level = LogFilter.All)
        assertFalse(q.accepts(line("HWUI")))
        assertTrue(q.accepts(line("RootBeer")))
        assertTrue(q.copy(hideSystem = false).accepts(line("HWUI")))
    }

    @Test
    fun anExplicitTagChoiceWinsOverTheSwitch() {
        val q = LogQuery(level = LogFilter.All, tags = setOf("HWUI"))
        assertTrue(q.accepts(line("HWUI")))
        assertFalse(q.accepts(line("RootBeer")))
    }

    @Test
    fun levelAndTextStillApply() {
        val q = LogQuery(level = LogFilter.Info, text = "token")
        assertFalse(q.accepts(line("A", LogLevel.Debug, "token ok")))
        assertFalse(q.accepts(line("A", LogLevel.Info, "nothing")))
        assertTrue(q.accepts(line("A", LogLevel.Info, "Token refreshed")))
    }

    @Test
    fun countsWhatEachFilterIsHiding() {
        val lines = listOf(line("HWUI"), line("HWUI"), line("RootBeer"), line("RootBeer", LogLevel.Debug), line("UserRepo", LogLevel.Verbose))
        val q = LogQuery(level = LogFilter.Info)
        assertEquals(2, q.hiddenAsSystem(lines))
        assertEquals(2, q.hiddenByLevel(lines)) // the Debug and Verbose lines from app tags
        assertEquals(0, q.copy(hideSystem = false).hiddenAsSystem(lines))
    }

    @Test
    fun chipsOfferBusyAppTagsFirstWithoutSystemNoise() {
        val lines = List(5) { line("okhttp.OkHttpClient") } + List(9) { line("HWUI") } + List(2) { line("RootBeer") } +
            line("RootBeer", LogLevel.Error)
        val chips = LogQuery().chipTags(lines)
        assertEquals(listOf("okhttp.OkHttpClient", "RootBeer"), chips.map { it.tag })
        assertEquals(1, chips.last().problems)
        assertTrue("HWUI" in LogQuery(hideSystem = false).chipTags(lines).map { it.tag })
    }

    @Test
    fun aChosenTagAlwaysKeepsItsChip() {
        val lines = (1..20).flatMap { i -> List(21 - i) { line("Tag$i") } }
        val chips = LogQuery(tags = setOf("Tag20")).chipTags(lines, limit = 3).map { it.tag }
        assertTrue("Tag20" in chips)
        assertEquals(4, chips.size)
    }
}
