package io.github.dirajnaik20.tracewell.engine

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.dirajnaik20.tracewell.core.CrashRecord
import io.github.dirajnaik20.tracewell.core.LogEvent
import io.github.dirajnaik20.tracewell.core.LogIntake
import io.github.dirajnaik20.tracewell.core.LogQuery
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val PUBLISH_INTERVAL_MS = 300L

/** Holds the captured log lines and the last crash for the Logs and Overview tabs. */
class LogViewModel(private val source: LogSource, private val crashStore: CrashStore) : ViewModel() {
    private val intake = LogIntake()

    private val mutableLines = MutableStateFlow<List<LogEvent>>(emptyList())
    /** Oldest first, at most 5,000. */
    val lines: StateFlow<List<LogEvent>> = mutableLines.asStateFlow()

    private val mutableCrash = MutableStateFlow<CrashRecord?>(null)
    val crash: StateFlow<CrashRecord?> = mutableCrash.asStateFlow()

    private val mutableError = MutableStateFlow<String?>(null)
    /** Why capture stopped, if the platform source failed. */
    val captureError: StateFlow<String?> = mutableError.asStateFlow()

    private val mutableQuery = MutableStateFlow(LogQuery())
    /** What the Logs tab filters by. Kept here so it survives switching tabs. */
    val query: StateFlow<LogQuery> = mutableQuery.asStateFlow()

    fun updateQuery(change: (LogQuery) -> LogQuery) {
        mutableQuery.update(change)
    }

    init {
        viewModelScope.launch {
            mutableCrash.value = try {
                withContext(Dispatchers.Default) { crashStore.last() }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                null
            }
        }
    }

    /**
     * Captures until cancelled. The UI runs this only while the app is in the foreground, so the
     * platform log is not read at all while Tracewell is closed. Lines reach the screen in batches
     * a few times a second rather than one recomposition per line.
     */
    suspend fun capture(): Unit = coroutineScope {
        intake.startSession()
        mutableError.value = null
        var dirty = false
        val publisher = launch {
            while (true) {
                delay(PUBLISH_INTERVAL_MS)
                if (dirty) {
                    dirty = false
                    mutableLines.value = intake.snapshot()
                }
            }
        }
        try {
            source.events(intake.lastTimeMillis).collect { if (intake.accept(it)) dirty = true }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            mutableError.value = e.message ?: "Log capture stopped."
        } finally {
            publisher.cancel()
            if (dirty) mutableLines.value = intake.snapshot()
        }
    }

    fun clearLines() {
        intake.clear()
        mutableLines.value = emptyList()
    }

    fun dismissCrash() {
        mutableCrash.value = null
        viewModelScope.launch { withContext(Dispatchers.Default) { crashStore.clear() } }
    }
}
