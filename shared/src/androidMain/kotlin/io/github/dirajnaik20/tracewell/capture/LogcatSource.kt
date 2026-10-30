package io.github.dirajnaik20.tracewell.capture

import android.os.Process
import io.github.dirajnaik20.tracewell.core.LogEvent
import io.github.dirajnaik20.tracewell.engine.LogSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.buffer
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.launch

/**
 * Runs `logcat` for this app's own process, which Android lets any app do without a permission.
 * The process lives only as long as the flow is collected; cancelling kills it, so nothing is
 * read while Tracewell is closed. logcat replays its buffer first, which is what fills the screen
 * with recent history on open.
 */
class LogcatSource(private val clock: () -> Long = System::currentTimeMillis) : LogSource {
    override fun events(sinceMillis: Long): Flow<LogEvent> = callbackFlow {
        val command = mutableListOf("logcat", "-v", "threadtime", "--pid=${Process.myPid()}")
        // Step back a second so a line at the cut-off is never missed; the caller drops repeats.
        if (sinceMillis > 0) command += listOf("-T", LogcatParser.sinceArgument(sinceMillis - 1_000))
        val process = ProcessBuilder(command).redirectErrorStream(true).start()

        val reader = launch(Dispatchers.IO) {
            try {
                process.inputStream.bufferedReader().useLines { lines ->
                    for (text in lines) {
                        LogcatParser.parse(text, clock())?.let { send(it) }
                    }
                }
                close()
            } catch (e: java.io.IOException) {
                // Reading fails when the process is destroyed on cancel; that is a normal stop.
                close()
            }
        }
        awaitClose {
            process.destroy()
            reader.cancel()
        }
    }.buffer(1024)
}
