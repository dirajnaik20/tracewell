package io.github.dirajnaik20.tracewell.engine

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

sealed interface DataUiState {
    data object Loading : DataUiState
    data class Loaded(val info: DatabaseInfo) : DataUiState
    data class Failed(val message: String) : DataUiState
}

/** Result of reading one page of a table. */
sealed interface PageUiState {
    data object Loading : PageUiState
    data class Loaded(val page: RowPage) : PageUiState
    data class Failed(val message: String) : PageUiState
}

/** Reads off the main thread and turns driver failures into messages instead of crashes. */
suspend fun DatabaseInspector.loadInfo(): DataUiState = try {
    DataUiState.Loaded(withContext(Dispatchers.Default) { readInfo() })
} catch (e: CancellationException) {
    throw e
} catch (e: Exception) {
    DataUiState.Failed(e.message ?: "Could not read the database.")
}

suspend fun DatabaseInspector.loadPage(table: String, offset: Long, limit: Int): PageUiState = try {
    PageUiState.Loaded(withContext(Dispatchers.Default) { readPage(table, offset, limit) })
} catch (e: CancellationException) {
    throw e
} catch (e: Exception) {
    PageUiState.Failed(e.message ?: "Could not read the table.")
}

private const val POLL_INTERVAL_MS = 1_000L
private const val MAX_KEPT_CHANGES = 200

/** Holds what the Overview and Data tabs show: the schema, and the live list of database changes. */
class InspectorViewModel(private val inspector: DatabaseInspector) : ViewModel() {
    private val mutableState = MutableStateFlow<DataUiState>(DataUiState.Loading)
    val state: StateFlow<DataUiState> = mutableState.asStateFlow()

    private val mutableChanges = MutableStateFlow<List<DbChange>>(emptyList())
    /** Newest first. */
    val changes: StateFlow<List<DbChange>> = mutableChanges.asStateFlow()

    private val mutableStreaming = MutableStateFlow(true)
    /** The timeline switch. While off, nothing polls. */
    val streaming: StateFlow<Boolean> = mutableStreaming.asStateFlow()

    init {
        refresh()
    }

    fun refresh() {
        viewModelScope.launch { mutableState.value = inspector.loadInfo() }
    }

    fun setStreaming(on: Boolean) {
        mutableStreaming.value = on
    }

    /**
     * Polls once a second for as long as it is running and the timeline is on. The UI runs this
     * only while the app is in the foreground, so a backgrounded app does no work.
     */
    suspend fun pollForChanges(): Unit = coroutineScope {
        streaming.collectLatest { on -> if (on) pollLoop() }
    }

    private suspend fun pollLoop() {
        val tracker = try {
            withContext(Dispatchers.Default) { inspector.openChangeTracker() }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            return
        }
        try {
            while (currentCoroutineContext().isActive) {
                val found = try {
                    withContext(Dispatchers.Default) { tracker.poll() }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    emptyList()
                }
                if (found.isNotEmpty()) {
                    mutableChanges.update { (found.reversed() + it).take(MAX_KEPT_CHANGES) }
                    refresh()
                }
                delay(POLL_INTERVAL_MS)
            }
        } finally {
            tracker.close()
        }
    }
}
