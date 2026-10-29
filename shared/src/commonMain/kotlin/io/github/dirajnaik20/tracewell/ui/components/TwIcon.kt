package io.github.dirajnaik20.tracewell.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

enum class TwGlyph {
    Overview, Data, Logs, Bundles, Search, Person, Check, Table, Document, Transaction,
    Network, Edit, Clock, Query, Chevron, Warning, Info, Alert, Sparkle, Terminal, Schema,
    More, Copy, Bulb, ChevronDown, Mic,
}

/**
 * Small stroke icons drawn in code so they tint with the theme and scale with the layout.
 * Placeholder until the Figma SVG exports are converted to vector resources.
 * Pass [description] for any icon that is the only label on a control.
 */
@Composable
fun TwIcon(
    glyph: TwGlyph,
    tint: Color,
    modifier: Modifier = Modifier,
    size: Dp = 20.dp,
    description: String? = null,
) {
    val semantic = if (description != null) Modifier.semantics { contentDescription = description } else Modifier
    Canvas(modifier.size(size).then(semantic)) {
        val w = this.size.minDimension
        drawGlyph(glyph, tint, w, Stroke(width = w * 0.09f, cap = StrokeCap.Round))
    }
}

private fun DrawScope.drawGlyph(glyph: TwGlyph, c: Color, w: Float, s: Stroke) {
    fun p(x: Float, y: Float) = Offset(x * w, y * w)
    fun line(x1: Float, y1: Float, x2: Float, y2: Float) = drawLine(c, p(x1, y1), p(x2, y2), s.width, StrokeCap.Round)
    fun box(x: Float, y: Float, bw: Float, bh: Float, r: Float = 0.1f) =
        drawRoundRect(c, p(x, y), Size(bw * w, bh * w), CornerRadius(r * w), style = s)
    fun circle(cx: Float, cy: Float, r: Float, fill: Boolean = false) =
        if (fill) drawCircle(c, r * w, p(cx, cy)) else drawCircle(c, r * w, p(cx, cy), style = s)

    when (glyph) {
        TwGlyph.Overview -> {
            drawArc(c, 180f, 180f, false, p(0.1f, 0.25f), Size(0.8f * w, 0.8f * w), style = s)
            line(0.5f, 0.65f, 0.72f, 0.38f)
            circle(0.5f, 0.65f, 0.05f, fill = true)
        }
        TwGlyph.Data -> {
            box(0.2f, 0.12f, 0.6f, 0.2f, 0.1f)
            line(0.2f, 0.22f, 0.2f, 0.78f); line(0.8f, 0.22f, 0.8f, 0.78f)
            drawArc(c, 0f, 180f, false, p(0.2f, 0.45f), Size(0.6f * w, 0.2f * w), style = s)
            drawArc(c, 0f, 180f, false, p(0.2f, 0.68f), Size(0.6f * w, 0.2f * w), style = s)
        }
        TwGlyph.Logs -> {
            box(0.22f, 0.12f, 0.56f, 0.76f, 0.08f)
            line(0.35f, 0.35f, 0.65f, 0.35f); line(0.35f, 0.5f, 0.65f, 0.5f); line(0.35f, 0.65f, 0.55f, 0.65f)
        }
        TwGlyph.Bundles -> {
            box(0.12f, 0.15f, 0.76f, 0.2f, 0.05f)
            box(0.18f, 0.35f, 0.64f, 0.5f, 0.05f)
            line(0.4f, 0.52f, 0.6f, 0.52f)
        }
        TwGlyph.Search -> {
            circle(0.44f, 0.44f, 0.28f)
            line(0.65f, 0.65f, 0.86f, 0.86f)
        }
        TwGlyph.Person -> {
            circle(0.5f, 0.32f, 0.15f, fill = true)
            drawArc(c, 180f, 180f, true, p(0.22f, 0.55f), Size(0.56f * w, 0.5f * w))
        }
        TwGlyph.Check -> {
            circle(0.5f, 0.5f, 0.38f)
            line(0.32f, 0.5f, 0.46f, 0.64f); line(0.46f, 0.64f, 0.7f, 0.36f)
        }
        TwGlyph.Table -> {
            box(0.14f, 0.18f, 0.72f, 0.64f, 0.08f)
            line(0.14f, 0.4f, 0.86f, 0.4f); line(0.4f, 0.4f, 0.4f, 0.82f)
        }
        TwGlyph.Document -> {
            box(0.24f, 0.12f, 0.52f, 0.76f, 0.08f)
            line(0.36f, 0.4f, 0.64f, 0.4f); line(0.36f, 0.56f, 0.64f, 0.56f)
        }
        TwGlyph.Transaction -> {
            box(0.14f, 0.14f, 0.72f, 0.72f, 0.12f)
            line(0.32f, 0.5f, 0.45f, 0.63f); line(0.45f, 0.63f, 0.68f, 0.37f)
        }
        TwGlyph.Network -> {
            line(0.15f, 0.35f, 0.82f, 0.35f); line(0.7f, 0.22f, 0.82f, 0.35f); line(0.7f, 0.48f, 0.82f, 0.35f)
            line(0.85f, 0.65f, 0.18f, 0.65f); line(0.3f, 0.52f, 0.18f, 0.65f); line(0.3f, 0.78f, 0.18f, 0.65f)
        }
        TwGlyph.Edit -> {
            line(0.15f, 0.3f, 0.55f, 0.3f); line(0.15f, 0.5f, 0.45f, 0.5f); line(0.15f, 0.7f, 0.4f, 0.7f)
            line(0.6f, 0.75f, 0.85f, 0.5f)
        }
        TwGlyph.Clock -> {
            circle(0.5f, 0.5f, 0.38f)
            line(0.5f, 0.28f, 0.5f, 0.5f); line(0.5f, 0.5f, 0.66f, 0.6f)
        }
        TwGlyph.Query -> {
            line(0.12f, 0.8f, 0.12f, 0.2f); line(0.12f, 0.8f, 0.9f, 0.8f)
            line(0.25f, 0.65f, 0.45f, 0.45f); line(0.45f, 0.45f, 0.58f, 0.58f); line(0.58f, 0.58f, 0.8f, 0.3f)
        }
        TwGlyph.Chevron -> {
            line(0.36f, 0.2f, 0.66f, 0.5f); line(0.66f, 0.5f, 0.36f, 0.8f)
        }
        TwGlyph.ChevronDown -> {
            line(0.2f, 0.36f, 0.5f, 0.66f); line(0.5f, 0.66f, 0.8f, 0.36f)
        }
        TwGlyph.Warning -> {
            line(0.5f, 0.14f, 0.88f, 0.82f); line(0.88f, 0.82f, 0.12f, 0.82f); line(0.12f, 0.82f, 0.5f, 0.14f)
            line(0.5f, 0.4f, 0.5f, 0.58f); circle(0.5f, 0.7f, 0.025f, fill = true)
        }
        TwGlyph.Info -> {
            circle(0.5f, 0.5f, 0.38f)
            line(0.5f, 0.46f, 0.5f, 0.68f); circle(0.5f, 0.33f, 0.03f, fill = true)
        }
        TwGlyph.Alert -> {
            circle(0.5f, 0.5f, 0.4f)
            line(0.5f, 0.28f, 0.5f, 0.54f); circle(0.5f, 0.69f, 0.035f, fill = true)
        }
        TwGlyph.Sparkle -> {
            line(0.5f, 0.12f, 0.5f, 0.88f); line(0.12f, 0.5f, 0.88f, 0.5f)
            line(0.27f, 0.27f, 0.73f, 0.73f); line(0.73f, 0.27f, 0.27f, 0.73f)
        }
        TwGlyph.Terminal -> {
            box(0.1f, 0.2f, 0.8f, 0.6f, 0.1f)
            line(0.25f, 0.4f, 0.4f, 0.5f); line(0.4f, 0.5f, 0.25f, 0.6f); line(0.5f, 0.62f, 0.7f, 0.62f)
        }
        TwGlyph.Schema -> {
            box(0.14f, 0.14f, 0.3f, 0.3f, 0.06f); box(0.56f, 0.56f, 0.3f, 0.3f, 0.06f)
            line(0.44f, 0.29f, 0.7f, 0.29f); line(0.7f, 0.29f, 0.7f, 0.56f)
        }
        TwGlyph.More -> {
            circle(0.25f, 0.5f, 0.05f, true); circle(0.5f, 0.5f, 0.05f, true); circle(0.75f, 0.5f, 0.05f, true)
        }
        TwGlyph.Copy -> {
            box(0.3f, 0.3f, 0.52f, 0.52f, 0.08f); box(0.16f, 0.16f, 0.52f, 0.52f, 0.08f)
        }
        TwGlyph.Bulb -> {
            circle(0.5f, 0.4f, 0.24f)
            line(0.4f, 0.78f, 0.6f, 0.78f); line(0.43f, 0.88f, 0.57f, 0.88f)
        }
        TwGlyph.Mic -> {
            box(0.38f, 0.1f, 0.24f, 0.42f, 0.12f)
            drawArc(c, 0f, 180f, false, p(0.26f, 0.3f), Size(0.48f * w, 0.4f * w), style = s)
            line(0.5f, 0.7f, 0.5f, 0.88f)
        }
    }
}
