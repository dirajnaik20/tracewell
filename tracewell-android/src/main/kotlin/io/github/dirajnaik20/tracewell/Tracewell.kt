package io.github.dirajnaik20.tracewell

import android.content.Context
import android.content.Intent
import io.github.dirajnaik20.tracewell.android.NetworkNotifier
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

    @Volatile
    internal var aiKey: String? = null

    @Volatile
    internal var aiModel: String? = null

    @Volatile
    internal var aiBaseUrl: String? = null

    @Volatile
    internal var showNotification: Boolean = true

    private val installed = AtomicBoolean(false)

    /**
     * Runs automatically at app start. Call again to choose [databaseName] (the default is the
     * app's largest database), supply an [aiKey], override [aiModel] (default
     * `openai/gpt-oss-120b`), or change [showNotification] (default `true`). [aiBaseUrl] points the
     * AI at any OpenAI-compatible API, such as `https://api.openai.com/v1` or
     * `http://10.0.2.2:11434/v1` for Ollama; the default is Groq, `https://api.groq.com/openai/v1`.
     * A key typed inside Tracewell on the phone is used before [aiKey]. Null options keep their
     * current values.
     */
    @JvmStatic
    @JvmOverloads
    @Synchronized
    fun install(
        context: Context,
        databaseName: String? = null,
        aiKey: String? = null,
        aiModel: String? = null,
        showNotification: Boolean? = null,
        aiBaseUrl: String? = null,
    ) {
        if (databaseName != null) this.databaseName = databaseName
        if (aiBaseUrl != null) this.aiBaseUrl = aiBaseUrl
        if (aiKey != null) this.aiKey = aiKey
        if (aiModel != null) this.aiModel = aiModel
        if (showNotification != null) this.showNotification = showNotification
        val firstInstall = installed.compareAndSet(false, true)
        if (!firstInstall && showNotification == null) return
        val app = context.applicationContext
        if (firstInstall) {
            AndroidCrashStore(app).install()
            pushLauncherShortcut(app)
        }
        if (this.showNotification) NetworkNotifier.start(app) else NetworkNotifier.stop(app)
    }

    // Preserve calls compiled against the old Kotlin default-argument method.
    @JvmStatic
    @JvmSynthetic
    @Deprecated("Binary compatibility bridge", level = DeprecationLevel.HIDDEN)
    @Suppress("UNUSED_PARAMETER")
    fun `install$default`(context: Context, databaseName: String?, mask: Int, marker: Any?) {
        install(context, databaseName = databaseName.takeUnless { mask and 2 != 0 })
    }

    /** Opens Tracewell in its own task, so it shows as a separate card in Recents. */
    @JvmStatic
    fun open(context: Context) {
        context.startActivity(
            Intent(context, TracewellActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        )
    }
}
