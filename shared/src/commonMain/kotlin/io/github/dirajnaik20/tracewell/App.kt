package io.github.dirajnaik20.tracewell

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import io.github.dirajnaik20.tracewell.engine.DataUiState
import io.github.dirajnaik20.tracewell.engine.InspectorViewModel
import io.github.dirajnaik20.tracewell.engine.DatabaseInspector
import io.github.dirajnaik20.tracewell.sample.SampleInspector
import io.github.dirajnaik20.tracewell.ui.components.TracewellTab
import io.github.dirajnaik20.tracewell.ui.components.TracewellTabBar
import io.github.dirajnaik20.tracewell.ui.components.TracewellTopBar
import io.github.dirajnaik20.tracewell.ui.screens.DataScreen
import io.github.dirajnaik20.tracewell.ui.screens.LogsScreen
import io.github.dirajnaik20.tracewell.ui.screens.OverviewScreen
import io.github.dirajnaik20.tracewell.ui.screens.TableDetailScreen
import io.github.dirajnaik20.tracewell.ui.theme.Tracewell
import io.github.dirajnaik20.tracewell.ui.theme.TracewellTheme

/**
 * [inspector] is the host app's database. Platforms with no driver wired up yet pass nothing
 * and get sample data.
 */
@Composable
@Preview
fun App(inspector: DatabaseInspector = SampleInspector()) {
    TracewellTheme {
        var tab by rememberSaveable { mutableStateOf(TracewellTab.Overview) }
        var openTable by rememberSaveable { mutableStateOf<String?>(null) }
        val model = viewModel { InspectorViewModel(inspector) }
        val dataState by model.state.collectAsState()
        val changes by model.changes.collectAsState()
        val streaming by model.streaming.collectAsState()
        // Polling runs only while the app is in the foreground.
        val lifecycle = LocalLifecycleOwner.current.lifecycle
        LaunchedEffect(model, lifecycle) {
            lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) { model.pollForChanges() }
        }
        val detail = openTable.takeIf { tab == TracewellTab.Data }

        Column(Modifier.fillMaxSize().background(Tracewell.colors.background).safeDrawingPadding()) {
            TracewellTopBar(detail ?: tab.label, onBack = detail?.let { { openTable = null } })
            Box(Modifier.weight(1f).fillMaxWidth()) {
                when (tab) {
                    TracewellTab.Overview -> OverviewScreen(
                        tables = (dataState as? DataUiState.Loaded)?.info?.tables?.size ?: 0,
                        changes = changes,
                        streaming = streaming,
                        onToggleStreaming = { model.setStreaming(!streaming) },
                    )
                    TracewellTab.Data ->
                        if (detail != null) TableDetailScreen(inspector, detail)
                        else DataScreen(dataState, changes, onRefresh = model::refresh, onOpenTable = { openTable = it })
                    TracewellTab.Logs -> LogsScreen()
                    TracewellTab.Bundles, TracewellTab.Search -> ComingSoon(tab.label)
                }
            }
            TracewellTabBar(selected = tab, onSelect = {
                // Tapping the Data tab again goes back to the table list, like a native tab bar.
                if (it == tab) openTable = null
                tab = it
            })
        }
    }
}

@Composable
private fun ComingSoon(name: String) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Text("$name is not built yet.", style = Tracewell.type.body, color = Tracewell.colors.contentSecondary)
    }
}
