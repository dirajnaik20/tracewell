package io.github.dirajnaik20.tracewell

import android.content.Context

/**
 * Same public API as the real SDK, with empty bodies. Add this as `releaseImplementation` so calls to
 * Tracewell still compile in release builds and do nothing. Keep this in step with the real `Tracewell`.
 */
object Tracewell {
    @JvmStatic
    @JvmOverloads
    @Suppress("UNUSED_PARAMETER")
    fun install(context: Context, databaseName: String? = null) = Unit

    @JvmStatic
    @Suppress("UNUSED_PARAMETER")
    fun open(context: Context) = Unit
}
