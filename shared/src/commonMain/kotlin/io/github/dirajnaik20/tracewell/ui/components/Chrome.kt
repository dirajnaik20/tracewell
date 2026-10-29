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
import androidx.compose.material3.Text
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
    Overview("Overview", TwGlyph.Overview),
    Data("Data", TwGlyph.Data),
    Logs("Logs", TwGlyph.Logs),
    Bundles("Bundles", TwGlyph.Bundles),
    Search("Search", TwGlyph.Search),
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
                    Text(tab.label, Modifier.padding(top = 2.dp), style = Tracewell.type.tabLabel, color = tint)
                }
            }
        }
    }
}

/** Large-title-free top bar: title on the left, one avatar button on the right. */
@Composable
fun TracewellTopBar(title: String, onBack: (() -> Unit)? = null) {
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
            Text(title, style = Tracewell.type.navTitle, color = colors.content, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Box(
            Modifier
                .size(TracewellSpacing.minTouchTarget)
                .pressable(onClickLabel = "Account") {},
            contentAlignment = Alignment.Center,
        ) {
            Box(Modifier.size(32.dp).clip(CircleShape).background(colors.accent), contentAlignment = Alignment.Center) {
                TwIcon(TwGlyph.Person, colors.onAccent, size = 14.dp, description = "Account")
            }
        }
    }
}
