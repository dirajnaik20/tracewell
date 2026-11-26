package io.github.dirajnaik20.tracewell.ui.components

import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.InlineTextContent
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import io.github.dirajnaik20.tracewell.ui.theme.Tracewell

/**
 * Text for lists. Material's `Text` reads several composition locals and rebuilds its style on every
 * call; this resolves the style once per change and defaults to the theme's content colour, which
 * matters when a screen builds dozens of rows while scrolling.
 */
@Composable
fun TwText(
    text: String,
    modifier: Modifier = Modifier,
    style: TextStyle = Tracewell.type.body,
    color: Color = Color.Unspecified,
    maxLines: Int = Int.MAX_VALUE,
    overflow: TextOverflow = TextOverflow.Clip,
    textDecoration: TextDecoration? = null,
) {
    val resolved = if (color == Color.Unspecified) Tracewell.colors.content else color
    val merged = remember(style, resolved, textDecoration) {
        style.merge(TextStyle(color = resolved, textDecoration = textDecoration))
    }
    BasicText(text, modifier, merged, overflow = overflow, maxLines = maxLines)
}

@Composable
internal fun TwText(
    text: AnnotatedString,
    style: TextStyle,
    inlineContent: Map<String, InlineTextContent>,
    maxLines: Int,
    onTextLayout: (TextLayoutResult) -> Unit,
) {
    BasicText(
        text = text,
        style = if (style.color == Color.Unspecified) style.copy(color = Tracewell.colors.content) else style,
        onTextLayout = onTextLayout,
        overflow = TextOverflow.Ellipsis,
        maxLines = maxLines,
        inlineContent = inlineContent,
    )
}
