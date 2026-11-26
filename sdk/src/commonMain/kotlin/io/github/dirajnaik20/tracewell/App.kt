package io.github.dirajnaik20.tracewell

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import io.github.dirajnaik20.tracewell.engine.InspectorViewModel
import io.github.dirajnaik20.tracewell.engine.LogViewModel
import io.github.dirajnaik20.tracewell.engine.NetworkViewModel
import io.github.dirajnaik20.tracewell.engine.TracewellHost
import io.github.dirajnaik20.tracewell.sample.SampleHost
import io.github.dirajnaik20.tracewell.ui.components.TracewellTab
import io.github.dirajnaik20.tracewell.ui.components.TracewellTabBar
import io.github.dirajnaik20.tracewell.ui.components.TracewellTopBar
import io.github.dirajnaik20.tracewell.ui.screens.CallDetailScreen
import io.github.dirajnaik20.tracewell.ui.screens.DataScreen
import io.github.dirajnaik20.tracewell.ui.screens.LogsScreen
import io.github.dirajnaik20.tracewell.ui.screens.NetworkScreen
import io.github.dirajnaik20.tracewell.ui.screens.TableDetailScreen
import io.github.dirajnaik20.tracewell.ui.theme.Tracewell
import io.github.dirajnaik20.tracewell.ui.theme.TracewellTheme
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

/**
 * [host] is what the platform supplies: database, log source and crash store. Platforms with none wired up yet pass nothing
 * and get sample data. [initialCallId] opens that call's detail on the Network tab, for a tap on a notification row.
 */
@Composable
fun App(
    host: TracewellHost = SampleHost(),
    initialTab: TracewellTab = TracewellTab.Data,
    initialCallId: Long? = null,
) {
    val inspector = host.inspector
    TracewellTheme {
        var tab by rememberSaveable { mutableStateOf(initialTab) }
        var openTable by rememberSaveable { mutableStateOf<String?>(null) }
        var openCall by rememberSaveable { mutableStateOf(initialCallId) }
        val model = viewModel { InspectorViewModel(inspector) }
        val dataState by model.state.collectAsState()
        val changes by model.changes.collectAsState()
        val live by model.streaming.collectAsState()
        val logModel = viewModel { LogViewModel(host.logs, host.crashes, explainer = host.ai) }
        val logLines by logModel.lines.collectAsState()
        val crash by logModel.crash.collectAsState()
        val captureError by logModel.captureError.collectAsState()
        val aiModelLabel by logModel.modelLabel.collectAsState()
        val logQuery by logModel.query.collectAsState()
        val explanations by logModel.explanations.collectAsState()
        val networkModel = viewModel { NetworkViewModel(host.network) }
        val networkQuery by networkModel.query.collectAsState()
        val liveCalls by host.network.calls.collectAsState(initial = host.network.snapshot)
        val interceptorActive by host.network.interceptorActive.collectAsState()
        // Paused means the Network tab stops moving; calls are still recorded and appear when you resume.
        val frozenCalls = remember(live) { if (live) null else host.network.snapshot }
        val calls = frozenCalls ?: liveCalls
        // Polling and log capture run only while the app is in the foreground and live updates are on.
        val lifecycle = LocalLifecycleOwner.current.lifecycle
        LaunchedEffect(model, logModel, lifecycle) {
            lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
                logModel.refreshModelLabel()
                launch { model.pollForChanges() }
                launch { model.streaming.collectLatest { on -> if (on) logModel.capture() } }
            }
        }
        val detail = openTable.takeIf { tab == TracewellTab.Data }
        val openedCall = openCall?.let { id -> calls.firstOrNull { it.id == id } }.takeIf { tab == TracewellTab.Network }

        Column(Modifier.fillMaxSize().background(Tracewell.colors.background).safeDrawingPadding()) {
            TracewellTopBar(
                title = detail ?: if (openedCall != null) "Request detail" else tab.label,
                live = live,
                onToggleLive = { model.setStreaming(!live) },
                onBack = when {
                    detail != null -> ({ openTable = null })
                    openedCall != null -> ({ openCall = null })
                    else -> null
                },
            )
            Box(Modifier.weight(1f).fillMaxWidth()) {
                when (tab) {
                    TracewellTab.Data ->
                        if (detail != null) TableDetailScreen(inspector, detail)
                        else DataScreen(dataState, changes, onRefresh = model::refresh, onOpenTable = { openTable = it })
                    TracewellTab.Network ->
                        if (openedCall != null) CallDetailScreen(openedCall, logLines, changes)
                        else NetworkScreen(
                            calls = calls,
                            totalSeen = host.network.totalSeen,
                            query = networkQuery,
                            onQueryChange = networkModel::updateQuery,
                            interceptorActive = interceptorActive,
                            live = live,
                            onOpen = { openCall = it },
                            onClear = networkModel::clear,
                            notifications = host.notifications,
                        )
                    TracewellTab.Logs -> LogsScreen(
                        lines = logLines,
                        query = logQuery,
                        onQueryChange = logModel::updateQuery,
                        crash = crash,
                        captureError = captureError,
                        live = live,
                        onClear = logModel::clearLines,
                        onDismissCrash = logModel::dismissCrash,
                        modelLabel = aiModelLabel,
                        onSaveAiKey = logModel::saveAiKey,
                        explanations = explanations,
                        onExplainCrash = logModel::explainCrash,
                        onExplainLine = logModel::explainLine,
                        onCancelExplain = logModel::cancelExplain,
                        onExplainAgain = logModel::explainAgain,
                    )
                }
            }
            TracewellTabBar(selected = tab, onSelect = {
                // Tapping the current tab again goes back to its list, like a native tab bar.
                if (it == tab) { openTable = null; openCall = null }
                tab = it
            })
        }
    }
}
