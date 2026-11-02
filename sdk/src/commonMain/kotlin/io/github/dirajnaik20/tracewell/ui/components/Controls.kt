package io.github.dirajnaik20.tracewell.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.dirajnaik20.tracewell.engine.formatCount
import io.github.dirajnaik20.tracewell.ui.theme.Tracewell
import io.github.dirajnaik20.tracewell.ui.theme.TracewellSpacing

/** A filter chip. The chosen one carries a tick as well as a colour. The pill is 32dp tall inside a 44dp touch target. */
@Composable
fun TwChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    count: Int? = null,
    warning: Boolean = false,
    describe: String = label,
) {
    val colors = Tracewell.colors
    Box(
        Modifier.heightIn(min = TracewellSpacing.minTouchTarget)
            .semantics { this.selected = selected }
            .pressable(role = Role.Button, onClickLabel = if (selected) "Stop filtering by $describe" else "Filter by $describe", onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Row(
            Modifier.heightIn(min = 32.dp).background(if (selected) colors.accentContainer else colors.tile, CircleShape)
                .padding(horizontal = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (selected) TwIcon(TwGlyph.Check, colors.accent, size = 14.dp)
            if (warning) TwIcon(TwGlyph.Warning, colors.warning, size = 14.dp, description = "has warnings or errors")
            TwText(
                label,
                style = if (selected) Tracewell.type.captionStrong else Tracewell.type.caption,
                color = if (selected) colors.accent else colors.content, maxLines = 1,
            )
            if (count != null) TwText(formatCount(count.toLong()), style = Tracewell.type.mono, color = colors.contentSecondary)
        }
    }
}

/** A search box with a clear button once something is typed. */
@Composable
fun TwSearchField(query: String, placeholder: String, onChange: (String) -> Unit, modifier: Modifier = Modifier) {
    val colors = Tracewell.colors
    Row(
        modifier.fillMaxWidth().heightIn(min = TracewellSpacing.minTouchTarget).clip(RoundedCornerShape(10.dp))
            .background(colors.tile).padding(start = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TwIcon(TwGlyph.Search, colors.contentSecondary, size = 16.dp)
        Box(Modifier.weight(1f)) {
            if (query.isEmpty()) TwText(placeholder, style = Tracewell.type.body, color = colors.contentSecondary)
            BasicTextField(
                value = query, onValueChange = onChange, singleLine = true,
                textStyle = Tracewell.type.body.copy(color = colors.content),
                cursorBrush = SolidColor(colors.accent),
                modifier = Modifier.fillMaxWidth(),
            )
        }
        if (query.isNotEmpty()) {
            Box(
                Modifier.heightIn(min = TracewellSpacing.minTouchTarget).widthIn44()
                    .pressable(onClickLabel = "Clear search") { onChange("") },
                contentAlignment = Alignment.Center,
            ) { TwText("Clear", style = Tracewell.type.captionStrong, color = colors.accent) }
        }
    }
}

private fun Modifier.widthIn44(): Modifier = this.padding(horizontal = 12.dp)

/** Two or three options in one rounded track, like an iOS segmented control. */
@Composable
fun <T> TwSegmented(options: List<T>, selected: T, label: (T) -> String, onSelect: (T) -> Unit, modifier: Modifier = Modifier) {
    val colors = Tracewell.colors
    Row(modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(colors.tile).padding(2.dp)) {
        options.forEach { option ->
            val isSelected = option == selected
            Box(
                Modifier.weight(1f).heightIn(min = TracewellSpacing.minTouchTarget).clip(RoundedCornerShape(8.dp))
                    .background(if (isSelected) colors.tileStrong else colors.tile)
                    .semantics { this.selected = isSelected }
                    .pressable(role = Role.Tab, onClickLabel = label(option)) { onSelect(option) }
                    .padding(horizontal = 8.dp),
                contentAlignment = Alignment.Center,
            ) {
                TwText(label(option), style = Tracewell.type.captionStrong, color = colors.content)
            }
        }
    }
}
