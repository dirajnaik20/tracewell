package io.github.dirajnaik20.tracewellsample

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import android.util.Log

/**
 * A small database standing in for the host app's own, so there is something real to inspect.
 * Written through the framework helper (the way a Room app would write it); Tracewell only reads.
 */
class SampleDatabase(context: Context) : SQLiteOpenHelper(context, NAME, null, 1) {

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL("CREATE TABLE users (id TEXT PRIMARY KEY NOT NULL, name TEXT NOT NULL, email TEXT, role TEXT NOT NULL, created_at INTEGER NOT NULL)")
        db.execSQL("CREATE TABLE audit_logs (event_id INTEGER PRIMARY KEY AUTOINCREMENT, actor TEXT NOT NULL, action TEXT NOT NULL, payload_json TEXT, duration_ms REAL)")
        db.execSQL("CREATE TABLE cached_preferences (pref_key TEXT PRIMARY KEY NOT NULL, raw_value TEXT, is_encrypted INTEGER NOT NULL DEFAULT 0, blob_value BLOB)")
        db.execSQL("CREATE VIEW admin_users AS SELECT id, name, email FROM users WHERE role = 'SUPER_ADMIN'")

        val roles = listOf("DEVELOPER", "SUPPORT", "SUPER_ADMIN", "VIEWER")
        val actions = listOf("login", "logout", "sync", "export", "delete")
        db.beginTransaction()
        try {
            repeat(120) { i ->
                db.execSQL(
                    "INSERT INTO users VALUES (?, ?, ?, ?, ?)",
                    arrayOf<Any?>("usr_%04d".format(i), "User $i", if (i % 7 == 0) null else "user$i@example.com", roles[i % roles.size], 1_700_000_000_000L + i * 86_400_000L),
                )
            }
            repeat(260) { i ->
                db.execSQL(
                    "INSERT INTO audit_logs (actor, action, payload_json, duration_ms) VALUES (?, ?, ?, ?)",
                    arrayOf<Any?>("usr_%04d".format(i % 120), actions[i % actions.size], """{"attempt":$i,"ok":true}""", i * 0.37),
                )
            }
            db.execSQL("INSERT INTO cached_preferences VALUES ('theme', 'dark', 0, NULL)")
            db.execSQL("INSERT INTO cached_preferences VALUES ('session_token', 'abc123', 1, x'DEADBEEF')")
            db.execSQL("INSERT INTO cached_preferences VALUES ('last_sync', NULL, 0, NULL)")
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    /**
     * Does one small write, the kind a real app does while someone uses it. [step] cycles through
     * adding a log row, changing a role, adding a user, touching a preference and pruning old logs.
     */
    fun simulateHostActivity(step: Int) {
        if (simulateLogs) logActivity(step)
        val db = writableDatabase
        val roles = listOf("DEVELOPER", "SUPPORT", "SUPER_ADMIN", "VIEWER")
        when (step % 5) {
            0 -> db.execSQL(
                "INSERT INTO audit_logs (actor, action, payload_json, duration_ms) VALUES (?, ?, ?, ?)",
                arrayOf<Any?>("usr_%04d".format(step % 120), "sync", """{"step":$step}""", step * 0.5),
            )
            1 -> db.execSQL("UPDATE users SET role = ? WHERE id = ?", arrayOf<Any?>(roles[(step / 5) % roles.size], "usr_%04d".format(step % 120)))
            2 -> db.execSQL(
                "INSERT OR REPLACE INTO users VALUES (?, ?, ?, ?, ?)",
                arrayOf<Any?>("usr_new%d".format(step), "New user $step", "new$step@example.com", "VIEWER", System.currentTimeMillis()),
            )
            3 -> db.execSQL("UPDATE cached_preferences SET raw_value = ? WHERE pref_key = 'last_sync'", arrayOf<Any?>("sync #$step"))
            else -> db.execSQL("DELETE FROM audit_logs WHERE event_id IN (SELECT event_id FROM audit_logs ORDER BY event_id LIMIT 1)")
        }
    }

    /** Whether [simulateHostActivity] also writes log lines, as a real app would around its work. */
    var simulateLogs = false

    private fun logActivity(step: Int) {
        when (step % 5) {
            0 -> Log.d("AuditRepo", "Recorded audit event #$step")
            1 -> Log.i("UserRepo", "Role updated for usr_%04d".format(step % 120))
            2 -> Log.i("UserRepo", "Created user usr_new$step")
            3 -> {
                // Same line twice in a row, to show repeats collapsing into one row.
                repeat(2) { Log.w("SyncWorker", "Retrying request: server busy") }
            }
            else -> if (step % 25 == 4) Log.e("SyncWorker", "Sync failed: timeout after 30000ms") else Log.d("AuditRepo", "Pruned oldest audit row")
        }
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit

    companion object {
        const val NAME = "tracewell-sample.db"
    }
}
