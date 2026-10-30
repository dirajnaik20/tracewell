package io.github.dirajnaik20.tracewell.sample

import io.github.dirajnaik20.tracewell.core.CrashRecord
import io.github.dirajnaik20.tracewell.core.LogEvent
import io.github.dirajnaik20.tracewell.core.LogLevel
import io.github.dirajnaik20.tracewell.engine.CrashStore
import io.github.dirajnaik20.tracewell.engine.LogSource
import io.github.dirajnaik20.tracewell.engine.TracewellHost
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow

/** Fixed lines and a fixed crash, for platforms with no real log capture yet (iOS, previews). */
private class SampleLogSource : LogSource {
    override fun events(sinceMillis: Long): Flow<LogEvent> = flow {
        val now = io.github.dirajnaik20.tracewell.engine.currentTimeMillis()
        val minute = 60_000L
        emit(LogEvent(now - 11 * minute, LogLevel.Info, "AuthWorker", "Token refreshed successfully: expires in 3599s"))
        emit(LogEvent(now - 7 * minute, LogLevel.Warning, "RoomQueryProfiler", "Slow query detected: 48ms on table audit_logs"))
        repeat(24) {
            emit(LogEvent(now - 4 * minute + it * 100L, LogLevel.Warning, "ImageLoader", "Failed to decode thumbnail webp: header corrupted at offset 0x04"))
        }
    }
}

private class SampleCrashStore : CrashStore {
    override fun last(): CrashRecord = SampleData.crash.copy(
        timeMillis = io.github.dirajnaik20.tracewell.engine.currentTimeMillis() - 12_000,
    )

    override fun clear() = Unit
}

fun SampleHost() = TracewellHost(SampleInspector(), SampleLogSource(), SampleCrashStore())
