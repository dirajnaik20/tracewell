package io.github.dirajnaik20.tracewell.ui.components

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.dirajnaik20.tracewell.ui.theme.Tracewell
import io.github.dirajnaik20.tracewell.ui.theme.TracewellSpacing

/** A status dot that pulses; the pulse stops under Reduce Motion. */
@Composable
fun LiveDot(color: Color, size: Dp = 8.dp, modifier: Modifier = Modifier) {
    val reduceMotion = Tracewell.accessibility.reduceMotion
    val pulse = if (reduceMotion) {
        0f
    } else {
        val transition = rememberInfiniteTransition(label = "live-dot")
        transition.animateFloat(
            initialValue = 0f, targetValue = 1f,
            animationSpec = infiniteRepeatable(tween(1400), RepeatMode.Restart), label = "pulse",
        ).value
    }
    Box(modifier.size(size * 2), contentAlignment = Alignment.Center) {
        if (!reduceMotion) {
            Box(Modifier.size(size * (1f + pulse)).alpha(0.6f * (1f - pulse)).background(color, CircleShape))
        }
        Box(Modifier.size(size).background(color, CircleShape))
    }
}

/** Rounded pill for "Streaming", "0.4ms avg" and similar. Always carries a word, never colour alone. */
@Composable
fun StatusPill(
    text: String,
    modifier: Modifier = Modifier,
    background: Color = Tracewell.colors.accentContainer,
    foreground: Color = Tracewell.colors.accent,
    textStyle: TextStyle = Tracewell.type.captionStrong,
) {
    Row(
        modifier.clip(CircleShape).background(background).padding(start = 6.dp, end = 10.dp, top = 2.dp, bottom = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        LiveDot(foreground, 5.dp)
        Text(text, style = textStyle, color = foreground)
    }
}

/** Small rounded tag such as ROOM, LOG, SQLITE. */
@Composable
fun Tag(
    text: String,
    modifier: Modifier = Modifier,
    background: Color = Tracewell.colors.tileStrong,
    foreground: Color = Tracewell.colors.contentSecondary,
    style: TextStyle = Tracewell.type.captionStrong,
) {
    Box(modifier.clip(RoundedCornerShape(TracewellSpacing.chipRadius)).background(background).padding(horizontal = 6.dp)) {
        Text(text, style = style, color = foreground)
    }
}

@Composable
fun GroupedCard(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Box(
        modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(TracewellSpacing.cardRadius))
            .background(Tracewell.colors.surface),
    ) { content() }
}

@Composable
fun InsetDivider(startInset: Dp = 52.dp) {
    Box(Modifier.fillMaxWidth().padding(start = startInset).height(1.dp).background(Tracewell.colors.divider))
}

@Composable
fun SectionLabel(text: String, modifier: Modifier = Modifier) {
    Text(text.uppercase(), modifier, style = Tracewell.type.sectionLabel, color = Tracewell.colors.contentSecondary)
}

@Composable
fun IconTile(
    glyph: TwGlyph,
    modifier: Modifier = Modifier,
    tileColor: Color = Tracewell.colors.tile,
    tint: Color = Tracewell.colors.content,
    tileSize: Dp = 36.dp,
) {
    Box(
        modifier.size(tileSize).clip(RoundedCornerShape(TracewellSpacing.tileRadius)).background(tileColor),
        contentAlignment = Alignment.Center,
    ) { TwIcon(glyph, tint, size = tileSize * 0.5f) }
}
