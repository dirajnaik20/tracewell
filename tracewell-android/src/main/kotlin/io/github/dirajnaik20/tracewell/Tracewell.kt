package io.github.dirajnaik20.tracewell

import android.content.Context
import android.content.Intent
import io.github.dirajnaik20.tracewell.android.TracewellActivity
import io.github.dirajnaik20.tracewell.android.pushLauncherShortcut
import io.github.dirajnaik20.tracewell.capture.AndroidCrashStore
import java.util.concurrent.atomic.AtomicBoolean

/**
 * The public face of the Tracewell SDK. Add the SDK as `debugImplementation` and it starts by
 * itself; nothing here needs to be called. The no-op artifact has the same functions with empty
 * bodies, so code that calls them still compiles in release builds.
 */
object Tracewell {
    @Volatile
    internal var databaseName: String? = null

    private val installed = AtomicBoolean(false)

    /**
     * Starts the crash hook and adds the launcher shortcut. Runs automatically at app start, so
     * call it yourself only to choose [databaseName]; without one, Tracewell uses the app's
     * largest database.
     */
    @JvmStatic
    @JvmOverloads
    fun install(context: Context, databaseName: String? = null) {
        if (databaseName != null) this.databaseName = databaseName
        if (!installed.compareAndSet(false, true)) return
        val app = context.applicationContext
        AndroidCrashStore(app).install()
        pushLauncherShortcut(app)
    }

    /** Opens Tracewell in its own task, so it shows as a separate card in Recents. */
    @JvmStatic
    fun open(context: Context) {
        context.startActivity(
            Intent(context, TracewellActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        )
    }
}
