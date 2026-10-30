package io.github.dirajnaik20.tracewell

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.Preview
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.sqlite.driver.AndroidSQLiteDriver
import io.github.dirajnaik20.tracewell.capture.AndroidCrashStore
import io.github.dirajnaik20.tracewell.capture.LogcatSource
import io.github.dirajnaik20.tracewell.engine.SqliteInspector
import io.github.dirajnaik20.tracewell.engine.TracewellHost
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class MainActivity : ComponentActivity() {
    private lateinit var helper: SampleDatabase

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)

        // Creates and seeds the sample database on first launch. The helper stays open: it plays
        // the host app, and Tracewell reads the same file through its own connection.
        helper = SampleDatabase(this)
        helper.writableDatabase
        val inspector = SqliteInspector(
            driver = AndroidSQLiteDriver(),
            path = getDatabasePath(SampleDatabase.NAME).absolutePath,
            displayName = SampleDatabase.NAME,
        )

        // A stand-in for the host app using its database: one small write every 4 seconds
        // while the screen is up.
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.RESUMED) {
                var step = 0
                while (true) {
                    delay(4_000)
                    withContext(Dispatchers.IO) { helper.simulateHostActivity(step++) }
                }
            }
        }

        val crashes = AndroidCrashStore(this).also { it.install() }
        helper.simulateLogs = true
        if (intent.getBooleanExtra(EXTRA_CRASH, false)) {
            // Test hook: `adb shell am start ... --ez crash true` takes the app down after a moment.
            window.decorView.postDelayed({ renderAvatar(null) }, 2_500)
        }

        setContent {
            App(TracewellHost(inspector, LogcatSource(), crashes))
        }
    }

    private fun renderAvatar(profile: String?): Int =
        profile?.length ?: throw NullPointerException("Attempt to invoke virtual method on a null object reference")

    override fun onDestroy() {
        helper.close()
        super.onDestroy()
    }
}

private const val EXTRA_CRASH = "crash"

@Preview
@Composable
fun AppAndroidPreview() {
    App()
}
