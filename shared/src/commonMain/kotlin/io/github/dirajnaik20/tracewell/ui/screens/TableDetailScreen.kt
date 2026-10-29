package io.github.dirajnaik20.tracewell.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.dirajnaik20.tracewell.engine.DatabaseInspector
import io.github.dirajnaik20.tracewell.engine.PageUiState
import io.github.dirajnaik20.tracewell.engine.RowPage
import io.github.dirajnaik20.tracewell.engine.formatCount
import io.github.dirajnaik20.tracewell.engine.loadPage
import io.github.dirajnaik20.tracewell.ui.components.GroupedCard
import io.github.dirajnaik20.tracewell.ui.components.pressable
import io.github.dirajnaik20.tracewell.ui.theme.Tracewell
import io.github.dirajnaik20.tracewell.ui.theme.TracewellSpacing

private const val PAGE_SIZE = 50
private val CellWidth = 140.dp

/** Read-only rows of one table, 50 at a time. */
@Composable
fun TableDetailScreen(inspector: DatabaseInspector, table: String, modifier: Modifier = Modifier) {
    var offset by rememberSaveable(table) { mutableLongStateOf(0L) }
    val state by produceState<PageUiState>(PageUiState.Loading, table, offset) {
        value = PageUiState.Loading
        value = inspector.loadPage(table, offset, PAGE_SIZE)
    }

    Column(
        modifier.fillMaxWidth().verticalScroll(rememberScrollState())
            .padding(horizontal = TracewellSpacing.screenEdge, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        when (val current = state) {
            PageUiState.Loading ->
                Text("Reading rows…", style = Tracewell.type.body, color = Tracewell.colors.contentSecondary)
            is PageUiState.Failed ->
                Text(current.message, style = Tracewell.type.mono, color = Tracewell.colors.error)
            is PageUiState.Loaded -> {
                RowGrid(current.page)
                Pager(
                    current.page,
                    onPrevious = { offset = (offset - PAGE_SIZE).coerceAtLeast(0) },
                    onNext = { offset += PAGE_SIZE },
                )
            }
        }
    }
}

@Composable
private fun RowGrid(page: RowPage) {
    val colors = Tracewell.colors
    GroupedCard {
        if (page.rows.isEmpty()) {
            Text("This table has no rows.", Modifier.padding(16.dp), style = Tracewell.type.body, color = colors.contentSecondary)
            return@GroupedCard
        }
        Column(Modifier.horizontalScroll(rememberScrollState())) {
            Row(Modifier.background(colors.tile)) {
                page.columns.forEach {
                    Text(
                        it, Modifier.width(CellWidth).padding(horizontal = 12.dp, vertical = 10.dp),
                        style = Tracewell.type.monoStrong, color = colors.content, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            page.rows.forEachIndexed { index, row ->
                Row(Modifier.background(if (index % 2 == 0) colors.surface else colors.background)) {
                    row.forEach { cell ->
                        Text(
                            cell ?: "NULL", Modifier.width(CellWidth).padding(horizontal = 12.dp, vertical = 10.dp),
                            style = Tracewell.type.mono.let { if (cell == null) it.copy(fontStyle = FontStyle.Italic) else it },
                            color = if (cell == null) colors.contentSecondary else colors.content,
                            maxLines = 1, overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun Pager(page: RowPage, onPrevious: () -> Unit, onNext: () -> Unit) {
    val colors = Tracewell.colors
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
        PagerButton("Previous", enabled = page.hasPrevious, onClick = onPrevious)
        if (page.total > 0) {
            Text(
                "${formatCount(page.offset + 1)}–${formatCount(page.end)} of ${formatCount(page.total)}",
                style = Tracewell.type.mono, color = colors.contentSecondary,
            )
        }
        PagerButton("Next", enabled = page.hasNext, onClick = onNext)
    }
}

@Composable
private fun PagerButton(label: String, enabled: Boolean, onClick: () -> Unit) {
    val colors = Tracewell.colors
    Box(
        Modifier.heightIn(min = TracewellSpacing.minTouchTarget).clip(RoundedCornerShape(10.dp))
            .background(if (enabled) colors.accentContainer else colors.tile)
            .then(if (enabled) Modifier.pressable(onClickLabel = label, onClick = onClick) else Modifier)
            .padding(horizontal = 16.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(label, style = Tracewell.type.bodyStrong, color = if (enabled) colors.accent else colors.contentSecondary)
    }
}
