package io.github.dirajnaik20.tracewell

import android.content.Context

/**
 * Same public API as the real SDK, with empty bodies. Add this as `releaseImplementation` so calls to
 * Tracewell still compile in release builds and do nothing. Keep this in step with the real `Tracewell`.
 */
object Tracewell {
    /** Matches the debug SDK's database, AI and notification options for shared app code. */
    @JvmStatic
    @JvmOverloads
    @Suppress("UNUSED_PARAMETER")
    fun install(
        context: Context,
        databaseName: String? = null,
        aiKey: String? = null,
        aiModel: String? = null,
        showNotification: Boolean? = null,
        aiBaseUrl: String? = null,
    ) = Unit

    @JvmStatic
    @JvmSynthetic
    @Deprecated("Binary compatibility bridge", level = DeprecationLevel.HIDDEN)
    @Suppress("UNUSED_PARAMETER")
    fun `install$default`(context: Context, databaseName: String?, mask: Int, marker: Any?) = Unit

    @JvmStatic
    @Suppress("UNUSED_PARAMETER")
    fun open(context: Context) = Unit
}
