package io.github.dirajnaik20.tracewell.android

import android.content.Context
import androidx.sqlite.driver.AndroidSQLiteDriver
import io.github.dirajnaik20.tracewell.Tracewell
import io.github.dirajnaik20.tracewell.capture.AndroidCrashStore
import io.github.dirajnaik20.tracewell.capture.LogcatSource
import io.github.dirajnaik20.tracewell.engine.ChangeTracker
import io.github.dirajnaik20.tracewell.engine.DatabaseInfo
import io.github.dirajnaik20.tracewell.engine.DatabaseInspector
import io.github.dirajnaik20.tracewell.engine.RowPage
import io.github.dirajnaik20.tracewell.engine.SqliteInspector
import io.github.dirajnaik20.tracewell.engine.TracewellHost

/** Wires the shared screens to this app's database, log and crash file. */
internal fun createHost(context: Context): TracewellHost {
    val app = context.applicationContext
    val name = Tracewell.databaseName
        ?: DatabaseDiscovery.pick(app.databaseList().toList()) { app.getDatabasePath(it).length() }
    val inspector = if (name == null) {
        NoDatabaseInspector()
    } else {
        SqliteInspector(AndroidSQLiteDriver(), app.getDatabasePath(name).absolutePath, name)
    }
    return TracewellHost(inspector, LogcatSource(), AndroidCrashStore(app))
}

/** Picks the app's main database when the host did not name one. */
internal object DatabaseDiscovery {
    private val sidecarSuffixes = listOf("-journal", "-wal", "-shm", "-uid")

    /** The largest real database file; SQLite's journal, WAL and shared-memory files are skipped. */
    fun pick(names: List<String>, sizeOf: (String) -> Long): String? =
        names.filter { name -> sidecarSuffixes.none { name.endsWith(it) } }.maxByOrNull(sizeOf)
}

/** Stands in when the app has no database yet, so the Data tab explains instead of crashing. */
internal class NoDatabaseInspector : DatabaseInspector {
    private val message =
        "No database found in this app. Create one first, or call Tracewell.install(context, databaseName = \"...\")."

    override fun readInfo(): DatabaseInfo = throw IllegalStateException(message)
    override fun readPage(table: String, offset: Long, limit: Int): RowPage = throw IllegalStateException(message)
    override fun openChangeTracker(): ChangeTracker = throw IllegalStateException(message)
}
