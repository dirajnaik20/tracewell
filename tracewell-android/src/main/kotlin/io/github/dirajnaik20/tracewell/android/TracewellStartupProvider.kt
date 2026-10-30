package io.github.dirajnaik20.tracewell.android

import android.content.ContentProvider
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.database.Cursor
import android.net.Uri
import androidx.core.content.pm.ShortcutInfoCompat
import androidx.core.content.pm.ShortcutManagerCompat
import androidx.core.graphics.drawable.IconCompat
import io.github.dirajnaik20.tracewell.Tracewell

/**
 * Starts Tracewell at app launch, before the host's own `Application`. A provider is the one hook that needs
 * no code from the host app, and unlike AndroidX Startup it cannot be switched off by the host removing
 * Startup's provider. It does almost nothing on the main thread.
 */
internal class TracewellStartupProvider : ContentProvider() {
    override fun onCreate(): Boolean {
        context?.let { Tracewell.install(it) }
        return true
    }

    override fun query(uri: Uri, projection: Array<String>?, selection: String?, selectionArgs: Array<String>?, sortOrder: String?): Cursor? = null
    override fun getType(uri: Uri): String? = null
    override fun insert(uri: Uri, values: ContentValues?): Uri? = null
    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<String>?): Int = 0
    override fun update(uri: Uri, values: ContentValues?, selection: String?, selectionArgs: Array<String>?): Int = 0
}

/** Adds a "Tracewell" entry to the app icon's long-press menu. The system call is slow, so it runs off the main thread. */
internal fun pushLauncherShortcut(context: Context) {
    Thread {
        try {
            val shortcut = ShortcutInfoCompat.Builder(context, SHORTCUT_ID)
                .setShortLabel(context.getString(R.string.tracewell_name))
                .setIcon(IconCompat.createWithResource(context, R.drawable.tracewell_shortcut))
                .setIntent(Intent(context, TracewellActivity::class.java).setAction(Intent.ACTION_VIEW))
                .build()
            ShortcutManagerCompat.pushDynamicShortcut(context, shortcut)
        } catch (e: Exception) {
            // A launcher that refuses shortcuts must never take the host app down.
        }
    }.apply { name = "tracewell-shortcut" }.start()
}

private const val SHORTCUT_ID = "tracewell"
