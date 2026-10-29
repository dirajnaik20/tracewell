package io.github.dirajnaik20.tracewell

import android.database.sqlite.SQLiteDatabase
import androidx.sqlite.driver.AndroidSQLiteDriver
import androidx.test.platform.app.InstrumentationRegistry
import io.github.dirajnaik20.tracewell.engine.SqliteInspector
import java.io.File
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Runs against the phone's real SQLite through the framework driver. */
class SqliteInspectorDeviceTest {
    private lateinit var file: File
    private lateinit var inspector: SqliteInspector

    @BeforeTest
    fun setUp() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        file = File(context.cacheDir, "inspector-test.db").also { it.delete() }
        SQLiteDatabase.openOrCreateDatabase(file, null).use { db ->
            db.execSQL("CREATE TABLE people (id INTEGER PRIMARY KEY, name TEXT NOT NULL, note TEXT, photo BLOB)")
            db.execSQL("CREATE TABLE \"odd \"\"name\" (a TEXT)")
            db.execSQL("CREATE VIEW named AS SELECT name FROM people")
            repeat(7) { db.execSQL("INSERT INTO people (name, note) VALUES ('p$it', ${if (it == 0) "NULL" else "'n$it'"})") }
            db.execSQL("INSERT INTO people (name, photo) VALUES ('blob', x'0102030405')")
        }
        inspector = SqliteInspector(AndroidSQLiteDriver(), file.absolutePath, "inspector-test.db")
    }

    @AfterTest
    fun tearDown() {
        file.delete()
    }

    @Test
    fun readsSchemaAndCounts() {
        val info = inspector.readInfo()
        assertEquals(listOf("named", "odd \"name", "people"), info.tables.map { it.name })
        val people = info.tables.first { it.name == "people" }
        assertEquals(8, people.rowCount)
        assertEquals(listOf("id", "name", "note", "photo"), people.columns.map { it.name })
        assertTrue(people.columns.first().isPrimaryKey)
        assertTrue(people.columns[1].notNull)
        assertTrue(info.tables.first { it.name == "named" }.isView)
        assertTrue(info.sizeBytes > 0)
        assertEquals("UTF-8", info.encoding)
    }

    @Test
    fun pagesThroughRowsAndRendersNullsAndBlobs() {
        val first = inspector.readPage("people", offset = 0, limit = 5)
        assertEquals(5, first.rows.size)
        assertTrue(first.hasNext)
        assertNull(first.rows[0][2])
        assertEquals("n1", first.rows[1][2])

        val last = inspector.readPage("people", offset = 5, limit = 5)
        assertEquals(3, last.rows.size)
        assertTrue(last.hasPrevious)
        assertEquals(false, last.hasNext)
        assertEquals("<blob 5 bytes>", last.rows.last()[3])
    }

    @Test
    fun rejectsUnknownTableNames() {
        assertFailsWith<IllegalArgumentException> { inspector.readPage("people; DROP TABLE people", 0, 10) }
        assertEquals(8, inspector.readPage("people", 0, 1).total)
    }

    @Test
    fun readsTablesWithQuotesInTheirName() {
        assertEquals(0, inspector.readPage("odd \"name", 0, 10).total)
    }
}
