package io.github.dirajnaik20.tracewell.engine

import io.github.dirajnaik20.tracewell.core.AiExplainer
import io.github.dirajnaik20.tracewell.core.CrashRecord
import io.github.dirajnaik20.tracewell.core.LogEvent
import io.github.dirajnaik20.tracewell.net.NetworkCapture
import io.github.dirajnaik20.tracewell.net.NetworkStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow

/** Supplies log lines from the platform. Everything after this (filters, collapsing) is shared. */
interface LogSource {
    /**
     * Lines at or after [sinceMillis] (0 for as much history as the platform keeps), then new lines
     * as they arrive. Collecting starts capture; cancelling stops it, so nothing runs while the UI
     * is closed. The same line may be delivered again after a restart; the caller de-duplicates.
     */
    fun events(sinceMillis: Long): Flow<LogEvent>
}

/** Where the platform crash hook leaves its record for the next launch. */
interface CrashStore {
    fun last(): CrashRecord?
    fun clear()
}

/** Lets the Network tab ask for notification permission and open platform settings. */
interface NotificationControl {
    val needsPrompt: StateFlow<Boolean>
    fun request()
    fun dismissPrompt()
    fun openSettings() = Unit
}

/** Everything Tracewell needs from the host app's platform. */
class TracewellHost(
    val inspector: DatabaseInspector,
    val logs: LogSource,
    val crashes: CrashStore,
    /** The API calls captured by the Tracewell OkHttp interceptor. */
    val network: NetworkStore = NetworkCapture.store,
    val ai: AiExplainer? = null,
    val notifications: NotificationControl? = null,
)
