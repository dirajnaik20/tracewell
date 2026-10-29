package io.github.dirajnaik20.tracewell

import android.database.sqlite.SQLiteDatabase
import androidx.sqlite.driver.AndroidSQLiteDriver
import androidx.test.platform.app.InstrumentationRegistry
import io.github.dirajnaik20.tracewell.engine.ChangeKind
import io.github.dirajnaik20.tracewell.engine.SqliteChangeTracker
import java.io.File
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** The "host app" writes through the framework; the tracker watches through its own connection. */
class SqliteChangeTrackerDeviceTest {
    private lateinit var file: File
    private lateinit var host: SQLiteDatabase

    @BeforeTest
    fun setUp() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        file = File(context.cacheDir, "tracker-test.db").also { it.delete() }
        host = SQLiteDatabase.openOrCreateDatabase(file, null)
        host.execSQL("CREATE TABLE users (id TEXT PRIMARY KEY NOT NULL, role TEXT)")
        host.execSQL("CREATE TABLE notes (body TEXT)") // no primary key: tracked by rowid
        host.execSQL("INSERT INTO users VALUES ('u1', 'DEV')")
    }

    @AfterTest
    fun tearDown() {
        host.close()
        file.delete()
    }

    private fun tracker(smallTableRows: Int = 1000) =
        SqliteChangeTracker(AndroidSQLiteDriver().open(file.absolutePath), clock = { 42L }, smallTableRows = smallTableRows)

    @Test
    fun baselineAndIdlePollsReturnNothing() {
        tracker().use {
            assertTrue(it.poll().isEmpty())
            assertTrue(it.poll().isEmpty())
        }
    }

    @Test
    fun seesInsertsUpdatesAndDeletesFromAnotherConnection() {
        tracker().use { tracker ->
            tracker.poll()

            host.execSQL("INSERT INTO users VALUES ('u2', 'OPS')")
            val added = tracker.poll().single()
            assertEquals(ChangeKind.Added, added.kind)
            assertEquals("Row added to users", added.summary)
            assertEquals("id: u2 · role: OPS", added.detail)
            assertEquals(42L, added.timeMillis)

            host.execSQL("UPDATE users SET role = 'ADMIN' WHERE id = 'u1'")
            val updated = tracker.poll().single()
            assertEquals("users.role mutated", updated.summary)
            assertEquals("DEV", updated.before)
            assertEquals("ADMIN", updated.after)

            host.execSQL("DELETE FROM users WHERE id = 'u2'")
            assertEquals("Row removed from users", tracker.poll().single().summary)

            assertTrue(tracker.poll().isEmpty())
        }
    }

    @Test
    fun tracksTablesWithoutAPrimaryKeyByRowId() {
        tracker().use { tracker ->
            tracker.poll()
            host.execSQL("INSERT INTO notes VALUES ('hello')")
            val change = tracker.poll().single()
            assertEquals("Row added to notes", change.summary)
            assertEquals("rowid: 1 · body: hello", change.detail)
        }
    }

    @Test
    fun bigTablesReportCountsWithoutValues() {
        tracker(smallTableRows = 1).use { tracker ->
            tracker.poll()
            host.execSQL("INSERT INTO users VALUES ('u2', 'OPS')")
            host.execSQL("INSERT INTO users VALUES ('u3', 'OPS')")
            val change = tracker.poll().single { it.table == "users" }
            assertEquals("2 rows added to users", change.summary)
            assertEquals("", change.detail)
        }
    }

    @Test
    fun seesNewAndDroppedTables() {
        tracker().use { tracker ->
            tracker.poll()
            host.execSQL("CREATE TABLE extra (a TEXT)")
            assertEquals("Table extra created", tracker.poll().single().summary)
            host.execSQL("DROP TABLE extra")
            assertEquals("Table extra dropped", tracker.poll().single().summary)
        }
    }
}
