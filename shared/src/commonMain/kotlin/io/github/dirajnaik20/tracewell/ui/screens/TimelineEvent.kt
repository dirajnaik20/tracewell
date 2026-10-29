package io.github.dirajnaik20.tracewell.ui.screens

import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.produceState
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import io.github.dirajnaik20.tracewell.engine.ChangeKind
import io.github.dirajnaik20.tracewell.engine.DbChange
import io.github.dirajnaik20.tracewell.engine.currentTimeMillis
import io.github.dirajnaik20.tracewell.engine.formatAgo
import io.github.dirajnaik20.tracewell.ui.components.TwGlyph
import kotlinx.coroutines.delay

/** One row of the Overview timeline, ready to draw. */
data class TimelineEvent(
    val title: String,
    val ago: String,
    val tag: String,
    val detail: String,
    val glyph: TwGlyph,
    /** Accent-tinted tile and tag, used for database and network events. */
    val accented: Boolean,
    val before: String? = null,
    val after: String? = null,
    val httpMethod: String? = null,
    val monoTitle: Boolean = false,
)

fun DbChange.toTimelineEvent(now: Long) = TimelineEvent(
    title = summary,
    ago = formatAgo(now - timeMillis),
    tag = "SQLITE",
    detail = detail,
    glyph = when (kind) {
        ChangeKind.Updated -> TwGlyph.Edit
        ChangeKind.Created, ChangeKind.Dropped -> TwGlyph.Schema
        else -> TwGlyph.Table
    },
    accented = true,
    before = before,
    after = after,
)

/**
 * The current time, refreshed every second while the screen is in the foreground. Stops with the
 * lifecycle so a backgrounded app does no work.
 */
@Composable
fun rememberNowMillis(): State<Long> {
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    return produceState(currentTimeMillis(), lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            while (true) {
                value = currentTimeMillis()
                delay(1_000)
            }
        }
    }
}
