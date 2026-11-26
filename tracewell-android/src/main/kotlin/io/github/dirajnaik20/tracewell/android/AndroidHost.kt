package io.github.dirajnaik20.tracewell.android

import android.content.Context
import androidx.sqlite.driver.AndroidSQLiteDriver
import io.github.dirajnaik20.tracewell.Tracewell
import io.github.dirajnaik20.tracewell.capture.LogcatSource
import io.github.dirajnaik20.tracewell.engine.ChangeTracker
import io.github.dirajnaik20.tracewell.engine.DatabaseInfo
import io.github.dirajnaik20.tracewell.engine.DatabaseInspector
import io.github.dirajnaik20.tracewell.engine.NotificationControl
import io.github.dirajnaik20.tracewell.engine.RowPage
import io.github.dirajnaik20.tracewell.engine.SqliteInspector
import io.github.dirajnaik20.tracewell.engine.TracewellHost

/** Wires the shared screens to this app's database, log and crash file. */
internal fun createHost(context: Context, notifications: NotificationControl? = null): TracewellHost {
    val app = context.applicationContext
    val name = Tracewell.databaseName
        ?: DatabaseDiscovery.pick(app.databaseList().toList()) { app.getDatabasePath(it).length() }
    val inspector = if (name == null) {
        NoDatabaseInspector()
    } else {
        SqliteInspector(AndroidSQLiteDriver(), app.getDatabasePath(name).absolutePath, name)
    }
    return TracewellHost(
        inspector,
        LogcatSource(),
        NetworkNotifier.crashStore(app),
        ai = aiExplainer(app),
        notifications = notifications,
    )
}

private const val SAVED_AI_KEY = "ai_key"

/**
 * A key typed inside Tracewell is kept in the app's private storage on this phone and used before
 * the one from code, so each tester can bring their own without a rebuild.
 */
private fun aiExplainer(app: Context): GroqExplainer {
    val preferences by lazy { app.getSharedPreferences("tracewell", Context.MODE_PRIVATE) }
    return GroqExplainer(
        key = { preferences.getString(SAVED_AI_KEY, null) ?: Tracewell.aiKey },
        model = { Tracewell.aiModel },
        baseUrl = { Tracewell.aiBaseUrl },
        storeKey = { key ->
            preferences.edit().apply { if (key == null) remove(SAVED_AI_KEY) else putString(SAVED_AI_KEY, key) }.apply()
        },
    )
}

/** Picks the app's own database when the host did not name one. */
internal object DatabaseDiscovery {
    private val sidecarSuffixes = listOf("-journal", "-wal", "-shm", "-uid")

    /** Databases that libraries create inside the app's folder: WorkManager, Firebase, Chucker and the like. */
    private val libraryPrefixes = listOf(
        "androidx.", "com.google.", "google_", "firebase", "crashlytics", "chucker", "leakcanary", "sentry",
        "modulein", "com.facebook", "com.microsoft", "com.segment", "com.mixpanel", "com.amplitude",
    )

    fun isLibraryDatabase(name: String): Boolean {
        val lower = name.lowercase()
        return libraryPrefixes.any { lower.startsWith(it) }
    }

    /**
     * The largest database file that is not a SQLite sidecar and not one a known library made. If every database
     * looks like a library's, falls back to the largest of those so there is still something to show.
     */
    fun pick(names: List<String>, sizeOf: (String) -> Long): String? {
        val real = names.filter { name -> sidecarSuffixes.none { name.endsWith(it) } }
        val own = real.filterNot(::isLibraryDatabase)
        return (own.ifEmpty { real }).maxByOrNull(sizeOf)
    }
}

/** Stands in when the app has no database yet, so the Data tab explains instead of crashing. */
internal class NoDatabaseInspector : DatabaseInspector {
    private val message =
        "No database found in this app. Create one first, or call Tracewell.install(context, databaseName = \"...\")."

    override fun readInfo(): DatabaseInfo = throw IllegalStateException(message)
    override fun readPage(table: String, offset: Long, limit: Int): RowPage = throw IllegalStateException(message)
    override fun openChangeTracker(): ChangeTracker = throw IllegalStateException(message)
}
