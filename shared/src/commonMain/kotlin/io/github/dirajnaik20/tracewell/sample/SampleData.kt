package io.github.dirajnaik20.tracewell.sample

import io.github.dirajnaik20.tracewell.core.CrashRecord
import io.github.dirajnaik20.tracewell.core.LogEvent
import io.github.dirajnaik20.tracewell.core.LogLevel

/** Placeholder content that mirrors the Figma frames, until real log capture replaces it. */
data class LogRowSample(val event: LogEvent, val ago: String, val repeats: Int)

object SampleData {
    val crash = CrashRecord(
        timeMillis = 0L,
        exceptionType = "java.lang.NullPointerException",
        message = "Attempt to invoke virtual method on a null object reference",
        location = "ProfileView.kt:142 in renderAvatar",
        stackTrace = listOf(
            "java.lang.NullPointerException: userProfile",
            "    at ProfileView.renderAvatar(ProfileView.kt:142)",
            "    at ProfileView.onDraw(ProfileView.kt:96)",
            "    at android.view.View.draw(View.java:21420)",
        ),
    )

    val logs = listOf(
        LogRowSample(LogEvent(0, LogLevel.Warning, "ImageLoader", "Failed to decode thumbnail webp: header corrupted at offset 0x04"), "4m ago", 24),
        LogRowSample(LogEvent(0, LogLevel.Warning, "RoomQueryProfiler", "Slow query detected: 48ms on table audit_logs"), "7m ago", 1),
        LogRowSample(LogEvent(0, LogLevel.Info, "AuthWorker", "Token refreshed successfully: expires in 3599s"), "11m ago", 1),
    )
}
