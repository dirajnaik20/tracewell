package io.github.dirajnaik20.tracewell.android

import android.content.Context
import android.content.Intent
import androidx.core.content.pm.ShortcutInfoCompat
import androidx.core.content.pm.ShortcutManagerCompat
import androidx.core.graphics.drawable.IconCompat
import androidx.startup.Initializer
import io.github.dirajnaik20.tracewell.Tracewell

/** Runs at app start through AndroidX Startup. Does almost nothing on the main thread. */
internal class TracewellInitializer : Initializer<Unit> {
    override fun create(context: Context) {
        Tracewell.install(context)
    }

    override fun dependencies(): List<Class<out Initializer<*>>> = emptyList()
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
