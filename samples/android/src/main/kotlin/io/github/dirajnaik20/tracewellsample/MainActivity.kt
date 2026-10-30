package io.github.dirajnaik20.tracewellsample

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import io.github.dirajnaik20.tracewell.Tracewell
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * A stand-in for a real app. It owns a database and writes to it, and logs while it does. Tracewell
 * is added in build.gradle.kts and needs no code here; the button just opens it from code too.
 */
class MainActivity : ComponentActivity() {
    private lateinit var helper: SampleDatabase

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)

        helper = SampleDatabase(this)
        helper.writableDatabase // creates and seeds the database on first launch
        helper.simulateLogs = true

        // One small write every 4 seconds while the screen is up, like an app being used.
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.RESUMED) {
                var step = 0
                while (true) {
                    delay(4_000)
                    withContext(Dispatchers.IO) { helper.simulateHostActivity(step++) }
                }
            }
        }

        if (intent.getBooleanExtra(EXTRA_CRASH, false)) {
            // Test hook: `adb shell am start ... --ez crash true` takes the app down after a moment.
            window.decorView.postDelayed({ renderAvatar(null) }, 2_500)
        }

        setContent {
            MaterialTheme(colorScheme = if (isSystemInDarkTheme()) darkColorScheme() else lightColorScheme()) {
                Surface(Modifier.fillMaxSize()) {
                    Column(
                        Modifier.safeDrawingPadding().padding(24.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text("Sample host app", style = MaterialTheme.typography.headlineSmall)
                        Text(
                            "This app writes to its own database and logs every few seconds. " +
                                "Tracewell watches it from the app icon's long-press menu, or from here.",
                            style = MaterialTheme.typography.bodyMedium,
                        )
                        Button(onClick = { Tracewell.open(this@MainActivity) }) { Text("Open Tracewell") }
                    }
                }
            }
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
