package io.github.dirajnaik20.tracewell.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.dirajnaik20.tracewell.ui.theme.Tracewell
import io.github.dirajnaik20.tracewell.ui.theme.TracewellSpacing

enum class TracewellTab(val label: String, val glyph: TwGlyph) {
    Data("Data", TwGlyph.Data),
    Network("Network", TwGlyph.Network),
    Logs("Logs", TwGlyph.Logs),
}

/** Compose-drawn tab bar. Phase 2 swaps this for native UITabBarController on iOS. */
@Composable
fun TracewellTabBar(selected: TracewellTab, onSelect: (TracewellTab) -> Unit) {
    val colors = Tracewell.colors
    Column(Modifier.fillMaxWidth().background(colors.chrome)) {
        Box(Modifier.fillMaxWidth().height(1.dp).background(colors.divider))
        Row(
            Modifier.fillMaxWidth().heightIn(min = 64.dp).padding(horizontal = 4.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TracewellTab.entries.forEach { tab ->
                val isSelected = tab == selected
                val tint = if (isSelected) colors.accent else colors.contentSecondary
                Column(
                    Modifier
                        .widthIn(min = TracewellSpacing.minTouchTarget)
                        .heightIn(min = TracewellSpacing.minTouchTarget)
                        .semantics { this.selected = isSelected }
                        .pressable(role = Role.Tab, onClickLabel = tab.label) { onSelect(tab) }
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    TwIcon(tab.glyph, tint, size = 20.dp)
                    TwText(tab.label, Modifier.padding(top = 2.dp), style = Tracewell.type.tabLabel, color = tint)
                }
            }
        }
    }
}

/** Title on the left (with a back arrow on detail screens), and one control on the right: pause or resume live updates. */
@Composable
fun TracewellTopBar(title: String, live: Boolean, onToggleLive: () -> Unit, onBack: (() -> Unit)? = null) {
    val colors = Tracewell.colors
    Row(
        Modifier.fillMaxWidth().background(colors.chrome).heightIn(min = 56.dp).padding(horizontal = TracewellSpacing.screenEdge),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
            if (onBack != null) {
                Box(
                    Modifier.size(TracewellSpacing.minTouchTarget).pressable(role = Role.Button, onClickLabel = "Back", onClick = onBack),
                    contentAlignment = Alignment.Center,
                ) {
                    TwIcon(TwGlyph.Chevron, colors.accent, Modifier.graphicsLayer(rotationZ = 180f), size = 18.dp, description = "Back")
                }
            }
            TwText(title, style = Tracewell.type.navTitle, color = colors.content, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Box(
            Modifier.heightIn(min = TracewellSpacing.minTouchTarget)
                .pressable(onClickLabel = if (live) "Pause live updates" else "Resume live updates", onClick = onToggleLive),
            contentAlignment = Alignment.CenterEnd,
        ) {
            Row(
                Modifier.background(if (live) colors.accentContainer else colors.tile, CircleShape)
                    .padding(start = if (live) 6.dp else 12.dp, end = 12.dp, top = 6.dp, bottom = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (live) LiveDot(colors.accent, 4.dp)
                TwText(
                    if (live) "Live" else "Paused",
                    style = Tracewell.type.captionStrong, color = if (live) colors.accent else colors.contentSecondary,
                )
            }
        }
    }
}
