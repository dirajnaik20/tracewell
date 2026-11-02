package io.github.dirajnaik20.tracewell.ui.screens

import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.produceState
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import io.github.dirajnaik20.tracewell.engine.currentTimeMillis
import kotlinx.coroutines.delay

/** Makes each key unique by numbering repeats, since a lazy list refuses duplicates. */
fun uniqueKeys(bases: List<String>): List<String> {
    val seen = HashMap<String, Int>()
    return bases.map { base ->
        val n = seen[base] ?: 0
        seen[base] = n + 1
        if (n == 0) base else "$base#$n"
    }
}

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
