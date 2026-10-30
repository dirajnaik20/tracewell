package io.github.dirajnaik20.tracewell.capture

import android.content.Context
import android.util.Log
import io.github.dirajnaik20.tracewell.core.CrashCodec
import io.github.dirajnaik20.tracewell.core.CrashRecord
import io.github.dirajnaik20.tracewell.engine.CrashStore
import java.io.File

/**
 * Leaves the last uncaught exception in a file so the next launch can show it. [install] chains
 * in front of whatever handler was already there, so the host's own crash reporting still runs.
 */
class AndroidCrashStore(context: Context) : CrashStore {
    private val file = File(context.filesDir, "tracewell/last-crash.txt")

    fun install() {
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            try {
                record(error)
            } catch (e: Throwable) {
                // Never let the crash hook itself replace the crash being reported.
            }
            previous?.uncaughtException(thread, error)
        }
    }

    /** Writes [error] as the last crash. Plain file writes only, since the process is about to die. */
    fun record(error: Throwable, nowMillis: Long = System.currentTimeMillis()) {
        file.parentFile?.mkdirs()
        val temp = File(file.parentFile, file.name + ".tmp")
        temp.writeText(CrashCodec.encode(error.toCrashRecord(nowMillis)))
        temp.renameTo(file)
    }

    override fun last(): CrashRecord? = try {
        if (file.exists()) CrashCodec.decode(file.readText()) else null
    } catch (e: Exception) {
        Log.w("Tracewell", "Could not read the last crash", e)
        null
    }

    override fun clear() {
        file.delete()
    }
}

internal fun Throwable.toCrashRecord(nowMillis: Long) = CrashRecord(
    timeMillis = nowMillis,
    exceptionType = javaClass.name,
    message = message,
    location = crashLocation(),
    stackTrace = Log.getStackTraceString(this).trimEnd().lines(),
)

/** "File.kt:142 in method", from the first frame that is not framework or library code. */
private fun Throwable.crashLocation(): String {
    val frames = stackTrace
    val frame = frames.firstOrNull { f -> ignoredPrefixes.none { f.className.startsWith(it) } } ?: frames.firstOrNull()
        ?: return javaClass.simpleName
    val file = frame.fileName ?: "Unknown"
    return if (frame.lineNumber >= 0) "$file:${frame.lineNumber} in ${frame.methodName}" else "$file in ${frame.methodName}"
}

private val ignoredPrefixes = listOf("java.", "javax.", "android.", "androidx.", "kotlin.", "kotlinx.", "com.android.", "dalvik.", "libcore.")
