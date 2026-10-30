package io.github.dirajnaik20.tracewell.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import io.github.dirajnaik20.tracewell.ui.components.TwText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.dirajnaik20.tracewell.engine.DataUiState
import io.github.dirajnaik20.tracewell.engine.DatabaseInfo
import io.github.dirajnaik20.tracewell.engine.DbChange
import io.github.dirajnaik20.tracewell.engine.formatAgo
import io.github.dirajnaik20.tracewell.engine.TableInfo
import io.github.dirajnaik20.tracewell.engine.formatBytes
import io.github.dirajnaik20.tracewell.engine.formatCount
import io.github.dirajnaik20.tracewell.ui.components.GroupedCard
import io.github.dirajnaik20.tracewell.ui.components.IconTile
import io.github.dirajnaik20.tracewell.ui.components.LiveDot
import io.github.dirajnaik20.tracewell.ui.components.SectionLabel
import io.github.dirajnaik20.tracewell.ui.components.StatusPill
import io.github.dirajnaik20.tracewell.ui.components.Tag
import io.github.dirajnaik20.tracewell.ui.components.TwGlyph
import io.github.dirajnaik20.tracewell.ui.components.TwIcon
import io.github.dirajnaik20.tracewell.ui.components.pressable
import io.github.dirajnaik20.tracewell.ui.theme.Tracewell
import io.github.dirajnaik20.tracewell.ui.theme.TracewellSpacing

private enum class DataViewMode(val label: String) { Cards("Cards"), Table("Table") }

@Composable
fun DataScreen(
    state: DataUiState,
    changes: List<DbChange>,
    onRefresh: () -> Unit,
    onOpenTable: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    var mode by remember { mutableStateOf(DataViewMode.Cards) }
    val now by rememberNowMillis()
    Column(
        modifier.fillMaxWidth().verticalScroll(rememberScrollState())
            .padding(horizontal = TracewellSpacing.screenEdge, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            StatusPill("Read-only")
            ViewModeToggle(mode) { mode = it }
        }
        when (state) {
            DataUiState.Loading ->
                TwText("Reading database…", style = Tracewell.type.body, color = Tracewell.colors.contentSecondary)
            is DataUiState.Failed -> FailureCard(state.message, onRefresh)
            is DataUiState.Loaded -> {
                DatabaseCard(state.info)
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    SectionLabel("Tables (${state.info.tables.size})")
                    Box(
                        Modifier.heightIn(min = TracewellSpacing.minTouchTarget).pressable(onClickLabel = "Refresh tables", onClick = onRefresh),
                        contentAlignment = Alignment.CenterEnd,
                    ) { TwText("Refresh", style = Tracewell.type.captionStrong, color = Tracewell.colors.accent) }
                }
                state.info.tables.forEach { table ->
                    val lastChange = changes.firstOrNull { it.table == table.name }?.timeMillis
                    TableCard(table, mode, lastChange?.let { now - it }) { onOpenTable(table.name) }
                }
            }
        }
        UtilitiesCard()
    }
}

@Composable
private fun FailureCard(message: String, onRetry: () -> Unit) {
    val colors = Tracewell.colors
    GroupedCard {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            TwText("Couldn't read the database", style = Tracewell.type.title, color = colors.error)
            TwText(message, style = Tracewell.type.mono, color = colors.contentSecondary)
            Box(
                Modifier.heightIn(min = TracewellSpacing.minTouchTarget).pressable(onClickLabel = "Try again", onClick = onRetry),
                contentAlignment = Alignment.CenterStart,
            ) { TwText("Try again", style = Tracewell.type.bodyStrong, color = colors.accent) }
        }
    }
}

@Composable
private fun ViewModeToggle(selected: DataViewMode, onSelect: (DataViewMode) -> Unit) {
    val colors = Tracewell.colors
    Row(Modifier.clip(RoundedCornerShape(8.dp)).background(colors.tile).padding(2.dp)) {
        DataViewMode.entries.forEach { option ->
            val isSelected = option == selected
            Row(
                Modifier
                    .heightIn(min = TracewellSpacing.minTouchTarget - 12.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(if (isSelected) colors.surface else colors.tile)
                    .semantics { this.selected = isSelected }
                    .pressable(role = Role.Tab, onClickLabel = "View as ${option.label}") { onSelect(option) }
                    .padding(horizontal = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TwIcon(if (option == DataViewMode.Cards) TwGlyph.Bundles else TwGlyph.Table, colors.content, size = 14.dp)
                TwText(option.label, style = Tracewell.type.captionStrong, color = colors.content)
            }
        }
    }
}

@Composable
private fun DatabaseCard(info: DatabaseInfo) {
    val colors = Tracewell.colors
    GroupedCard {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                IconTile(TwGlyph.Data, tileColor = colors.accentContainer, tint = colors.accent, tileSize = 44.dp)
                Column(Modifier.weight(1f)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                        TwText(info.name, style = Tracewell.type.title, color = colors.content)
                        Tag("SQLite ${info.sqliteVersion}", background = colors.tile)
                    }
                    TwText(info.path, style = Tracewell.type.mono, color = colors.contentSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Box(
                    Modifier.size(TracewellSpacing.minTouchTarget).pressable(onClickLabel = "More database actions") {},
                    contentAlignment = Alignment.Center,
                ) {
                    Box(Modifier.size(32.dp).clip(CircleShape).background(colors.tile), contentAlignment = Alignment.Center) {
                        TwIcon(TwGlyph.More, colors.content, size = 18.dp, description = "More database actions")
                    }
                }
            }
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).background(colors.tile).padding(12.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Stat("Tables", info.tables.size.toString())
                Stat("Size", formatBytes(info.sizeBytes))
                Stat("Encoding", info.encoding, accent = true)
            }
        }
    }
}

@Composable
private fun Stat(label: String, value: String, accent: Boolean = false) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        SectionLabel(label)
        TwText(value, style = Tracewell.type.title, color = if (accent) Tracewell.colors.accent else Tracewell.colors.content)
    }
}

/** [sinceChange] is how long ago the host last changed this table, or null if not seen since launch. */
@Composable
private fun TableCard(table: TableInfo, mode: DataViewMode, sinceChange: Long?, onOpen: () -> Unit) {
    val colors = Tracewell.colors
    val primaryKey = table.columns.filter { it.isPrimaryKey }.sortedBy { it.primaryKeyIndex }.joinToString { it.name }
    GroupedCard {
        Column(
            Modifier.pressable(onClickLabel = "Open ${table.name}", onClick = onOpen).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                IconTile(if (table.isView) TwGlyph.Query else TwGlyph.Table, tileColor = colors.accentContainer, tint = colors.accent)
                Column(Modifier.weight(1f)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        TwText(table.name, style = Tracewell.type.title, color = colors.content, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        val rows = if (table.rowCount == 1L) "row" else "rows"
                        Tag("${formatCount(table.rowCount)} $rows", background = colors.accentContainer, foreground = colors.accent)
                    }
                    TwText(if (table.isView) "View" else "Table", style = Tracewell.type.mono, color = colors.contentSecondary)
                }
                TwIcon(TwGlyph.Chevron, colors.contentSecondary, size = 14.dp)
            }
            Column(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).background(colors.tile).padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    TwText(
                        if (primaryKey.isEmpty()) "No primary key" else "Primary key: $primaryKey",
                        Modifier.weight(1f), style = Tracewell.type.caption, color = colors.contentSecondary,
                        maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                    TwText("${table.columns.size} COLUMNS", Modifier.padding(start = 8.dp), style = Tracewell.type.sectionLabel, color = colors.contentSecondary)
                }
                if (sinceChange != null) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (sinceChange < 10_000) LiveDot(colors.accent, 4.dp)
                        TwText("Changed ${formatAgo(sinceChange)}", style = Tracewell.type.caption, color = colors.contentSecondary)
                    }
                }
                if (mode == DataViewMode.Cards) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        table.columns.forEach {
                            Tag(if (it.isPrimaryKey) "${it.name} (PK)" else it.name, background = colors.surface, foreground = colors.content, style = Tracewell.type.mono)
                        }
                    }
                } else {
                    table.columns.forEach { column ->
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            TwText(column.name, style = Tracewell.type.mono, color = colors.content)
                            TwText(column.type.ifEmpty { "ANY" }, style = Tracewell.type.mono, color = colors.contentSecondary)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun UtilitiesCard() {
    val colors = Tracewell.colors
    GroupedCard {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                SectionLabel("Utilities & testing")
                TwText("Debugger v2.4", style = Tracewell.type.captionStrong, color = colors.accent)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                UtilityTile("Mock Data", "Inject 50 fixtures", TwGlyph.Sparkle, primary = true, modifier = Modifier.weight(1f))
                UtilityTile("Schema", "DDL & Index visualizer", TwGlyph.Schema, primary = false, modifier = Modifier.weight(1f))
            }
            Row(
                Modifier.fillMaxWidth().heightIn(min = TracewellSpacing.minTouchTarget)
                    .clip(RoundedCornerShape(8.dp)).background(colors.tile)
                    .pressable(onClickLabel = "Open Query Scratchpad") {}.padding(horizontal = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TwIcon(TwGlyph.Terminal, colors.contentSecondary, size = 18.dp)
                TwText("Open Query Scratchpad", Modifier.weight(1f), style = Tracewell.type.bodyStrong, color = colors.content)
                TwText("⌘K", style = Tracewell.type.mono, color = colors.contentSecondary)
            }
        }
    }
}

@Composable
private fun UtilityTile(title: String, subtitle: String, glyph: TwGlyph, primary: Boolean, modifier: Modifier) {
    val colors = Tracewell.colors
    val background = if (primary) colors.accent else colors.accentContainer
    val foreground = if (primary) colors.onAccent else colors.accent
    Column(
        modifier.heightIn(min = 80.dp).clip(RoundedCornerShape(12.dp)).background(background)
            .pressable(onClickLabel = title) {}.padding(12.dp),
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        TwIcon(glyph, foreground, size = 18.dp)
        Column {
            TwText(title, style = Tracewell.type.bodyStrong, color = foreground)
            TwText(subtitle, style = Tracewell.type.caption, color = foreground)
        }
    }
}
