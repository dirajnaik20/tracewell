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
import io.github.dirajnaik20.tracewell.engine.SqliteInspector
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

        setContent {
            App(inspector)
        }
    }

    override fun onDestroy() {
        helper.close()
        super.onDestroy()
    }
}

@Preview
@Composable
fun AppAndroidPreview() {
    App()
}
