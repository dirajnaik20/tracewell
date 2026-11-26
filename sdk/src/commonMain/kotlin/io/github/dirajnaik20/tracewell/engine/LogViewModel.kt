package io.github.dirajnaik20.tracewell.engine

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.dirajnaik20.tracewell.core.AiExplainer
import io.github.dirajnaik20.tracewell.core.AiFailure
import io.github.dirajnaik20.tracewell.core.AiPrompt
import io.github.dirajnaik20.tracewell.core.AiResult
import io.github.dirajnaik20.tracewell.core.CrashRecord
import io.github.dirajnaik20.tracewell.core.CrashSummarizer
import io.github.dirajnaik20.tracewell.core.LogEvent
import io.github.dirajnaik20.tracewell.core.LogIntake
import io.github.dirajnaik20.tracewell.core.LogQuery
import io.github.dirajnaik20.tracewell.core.PromptBuilder
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

private const val PUBLISH_INTERVAL_MS = 300L

sealed interface ExplainState {
    data object Idle : ExplainState
    data object Thinking : ExplainState
    data class Done(val answer: AiResult.Answer, val atMillis: Long) : ExplainState
    data class Failed(val reason: AiFailure, val detail: String? = null) : ExplainState
}

internal fun CrashRecord.explanationKey(): String = "crash:$timeMillis"
internal fun LogEvent.explanationKey(): String = "line:$timeMillis:$tag:${message.hashCode()}"

/** Holds the captured log lines and the last crash for the Logs and Overview tabs. */
class LogViewModel internal constructor(
    private val source: LogSource,
    private val crashStore: CrashStore,
    private val explainer: AiExplainer?,
    scope: CoroutineScope?,
) : ViewModel() {
    constructor(source: LogSource, crashStore: CrashStore, explainer: AiExplainer? = null) :
        this(source, crashStore, explainer, null)

    private val workScope = scope ?: viewModelScope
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

    private val mutableExplanations = MutableStateFlow<Map<String, ExplainState>>(emptyMap())
    val explanations: StateFlow<Map<String, ExplainState>> = mutableExplanations.asStateFlow()

    private val mutableModelLabel = MutableStateFlow(readModelLabel())
    /** The AI model's short name, or null while no key is set. */
    val modelLabel: StateFlow<String?> = mutableModelLabel.asStateFlow()

    private fun readModelLabel(): String? = try {
        explainer?.modelLabel
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        null
    }

    /** Re-reads whether a key is set, for a key the app passed in while Tracewell was in the background. */
    fun refreshModelLabel() {
        mutableModelLabel.value = readModelLabel()
    }

    /**
     * Keeps a key typed in Tracewell on this phone (blank removes it), then clears any "add a key" or
     * "key refused" message so the next tap tries again.
     */
    fun saveAiKey(key: String) {
        try {
            explainer?.saveKey(key.trim().takeIf { it.isNotEmpty() })
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            return
        }
        mutableModelLabel.value = readModelLabel()
        mutableExplanations.update { states ->
            states.filterValues { state ->
                !(state is ExplainState.Failed && (state.reason == AiFailure.NotConfigured || state.reason == AiFailure.KeyRefused))
            }
        }
    }

    private class ExplanationRequest(val line: LogEvent?) {
        val mutex = Mutex()
        var job: Job? = null
    }

    private val explanationRequests = mutableMapOf<String, ExplanationRequest>()

    fun updateQuery(change: (LogQuery) -> LogQuery) {
        mutableQuery.update(change)
    }

    init {
        workScope.launch {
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
        crash.value?.explanationKey()?.let { key ->
            explanationRequests.remove(key)?.job?.cancel()
            mutableExplanations.update { it - key }
        }
        mutableCrash.value = null
        workScope.launch {
            try {
                withContext(Dispatchers.Default) { crashStore.clear() }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // The saved crash is already dismissed in the UI.
            }
        }
    }

    fun explainCrash() {
        crash.value?.let { requestCrashExplanation(it, force = false) }
    }

    fun explainLine(event: LogEvent) {
        requestLineExplanation(event, force = false)
    }

    fun cancelExplain(key: String) {
        explanationRequests[key]?.job?.cancel()
        if (key in explanations.value) setExplanation(key, ExplainState.Idle)
    }

    fun explainAgain(key: String) {
        val savedCrash = crash.value
        if (savedCrash?.explanationKey() == key) {
            requestCrashExplanation(savedCrash, force = true)
        } else {
            explanationRequests[key]?.line?.let { requestLineExplanation(it, force = true) }
        }
    }

    private fun requestCrashExplanation(crash: CrashRecord, force: Boolean) {
        requestExplanation(crash.explanationKey(), force) {
            val beforeCrash = lines.value.takeWhile { it.timeMillis < crash.timeMillis }
            AiPrompt.forCrash(crash, CrashSummarizer.summarize(crash), beforeCrash.takeLast(PromptBuilder.CONTEXT_LINES))
        }
    }

    private fun requestLineExplanation(line: LogEvent, force: Boolean) {
        requestExplanation(line.explanationKey(), force, line) {
            val captured = lines.value
            val end = captured.indexOf(line).takeIf { it >= 0 }
                ?: captured.indexOfFirst { it.timeMillis >= line.timeMillis }.takeIf { it >= 0 }
                ?: captured.size
            AiPrompt.forLogLine(line, captured.subList((end - PromptBuilder.CONTEXT_LINES).coerceAtLeast(0), end))
        }
    }

    private fun requestExplanation(key: String, force: Boolean, line: LogEvent? = null, prompt: () -> String) {
        val request = explanationRequests.getOrPut(key) { ExplanationRequest(line) }
        if (request.job?.isActive == true || (!force && explanations.value[key] is ExplainState.Done)) return
        val provider = explainer
        if (provider == null || readModelLabel() == null) {
            setExplanation(key, ExplainState.Failed(AiFailure.NotConfigured))
            return
        }

        setExplanation(key, ExplainState.Thinking)
        val job = workScope.launch(start = CoroutineStart.LAZY) {
            try {
                // After Cancel, a retry waits for the previous request's I/O to finish closing.
                request.mutex.withLock {
                    val result = provider.explain(withContext(Dispatchers.Default) { prompt() })
                    ensureActive()
                    setExplanation(key, when (result) {
                        is AiResult.Answer -> ExplainState.Done(result, currentTimeMillis())
                        is AiResult.Failed -> ExplainState.Failed(result.reason, result.detail)
                    })
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                ensureActive()
                setExplanation(key, ExplainState.Failed(AiFailure.Other))
            } finally {
                if (request.job == coroutineContext[Job]) request.job = null
            }
        }
        request.job = job
        job.start()
    }

    private fun setExplanation(key: String, state: ExplainState) {
        mutableExplanations.update { it + (key to state) }
    }
}
