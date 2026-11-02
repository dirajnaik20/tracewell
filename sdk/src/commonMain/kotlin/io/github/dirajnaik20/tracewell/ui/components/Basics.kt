package io.github.dirajnaik20.tracewell.ui.components

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.dirajnaik20.tracewell.ui.theme.Tracewell
import io.github.dirajnaik20.tracewell.ui.theme.TracewellSpacing

/**
 * A status dot that pulses; the pulse stops under Reduce Motion. The animation is read while
 * drawing, so it never recomposes or re-measures anything: it costs one small redraw per frame.
 */
@Composable
fun LiveDot(color: Color, size: Dp = 8.dp, modifier: Modifier = Modifier) {
    val reduceMotion = Tracewell.accessibility.reduceMotion
    val pulse = if (reduceMotion) {
        null
    } else {
        rememberInfiniteTransition(label = "live-dot").animateFloat(
            initialValue = 0f, targetValue = 1f,
            animationSpec = infiniteRepeatable(tween(1400), RepeatMode.Restart), label = "pulse",
        )
    }
    Canvas(modifier.size(size * 2)) {
        val core = size.toPx() / 2
        pulse?.value?.let { p ->
            drawCircle(color.copy(alpha = 0.6f * (1f - p)), radius = core * (1f + p))
        }
        drawCircle(color, radius = core)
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
        modifier.background(background, CircleShape).padding(start = 6.dp, end = 10.dp, top = 2.dp, bottom = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        LiveDot(foreground, 5.dp)
        TwText(text, style = textStyle, color = foreground)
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
    Box(modifier.background(background, RoundedCornerShape(TracewellSpacing.chipRadius)).padding(horizontal = 6.dp)) {
        TwText(text, style = style, color = foreground)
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
    TwText(text.uppercase(), modifier, style = Tracewell.type.sectionLabel, color = Tracewell.colors.contentSecondary)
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
        modifier.size(tileSize).background(tileColor, RoundedCornerShape(TracewellSpacing.tileRadius)),
        contentAlignment = Alignment.Center,
    ) { TwIcon(glyph, tint, size = tileSize * 0.5f) }
}

/**
 * One row of a card that is split across lazy list items: the first row rounds the top corners,
 * the last rounds the bottom, so the rows together look like one grouped card.
 */
@Composable
fun CardRow(
    index: Int,
    count: Int,
    modifier: Modifier = Modifier,
    color: Color = Tracewell.colors.surface,
    content: @Composable () -> Unit,
) {
    val radius = TracewellSpacing.cardRadius
    val shape = RoundedCornerShape(
        topStart = if (index == 0) radius else 0.dp,
        topEnd = if (index == 0) radius else 0.dp,
        bottomStart = if (index == count - 1) radius else 0.dp,
        bottomEnd = if (index == count - 1) radius else 0.dp,
    )
    Box(modifier.fillMaxWidth().background(color, shape)) { content() }
}
