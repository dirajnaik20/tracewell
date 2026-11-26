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
import io.github.dirajnaik20.tracewell.okhttp.TracewellInterceptor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody

/**
 * A stand-in for a real app. It owns a database and writes to it, and logs while it does. Tracewell
 * starts automatically. The sample supplies an optional debug AI key and adds a button to open it.
 */
class MainActivity : ComponentActivity() {
    private lateinit var helper: SampleDatabase

    // How a real app adds Tracewell's API capture: one line where it builds its client.
    // Like a real app, other interceptors that add headers (a login token, a client id) come AFTER Tracewell's.
    private val client = OkHttpClient.Builder()
        .addInterceptor(TracewellInterceptor())
        .addInterceptor { chain ->
            chain.proceed(chain.request().newBuilder().header("X-App-Version", "1.0.0").header("Authorization", "Bearer sample-token").build())
        }
        .build()

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)

        if (BuildConfig.TRACEWELL_AI_KEY.isNotBlank()) {
            Tracewell.install(this, aiKey = BuildConfig.TRACEWELL_AI_KEY)
        }

        helper = SampleDatabase(this)
        helper.writableDatabase // creates and seeds the database on first launch
        helper.simulateLogs = true

        // One small write every 4 seconds while the screen is up, like an app being used.
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.RESUMED) {
                var step = 0
                while (true) {
                    delay(4_000)
                    withContext(Dispatchers.IO) {
                        helper.simulateHostActivity(step)
                        callApi(step)
                        step++
                    }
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

    /** A mix of good and bad API calls, so the Network tab has something to show. */
    private fun callApi(step: Int) {
        val json = "application/json".toMediaType()
        val request = when (step % 6) {
            // Every twelfth call is a very large response (about 1 MB of JSON), to show how a cut-off body reads.
            0 -> Request.Builder().url(if (step % 12 == 0) "https://jsonplaceholder.typicode.com/photos" else "https://jsonplaceholder.typicode.com/posts/${1 + step % 5}")
            1 -> Request.Builder().url("https://jsonplaceholder.typicode.com/posts")
                .post("""{"title":"hello","body":"from the sample app","userId":$step}""".toRequestBody(json))
            2 -> Request.Builder().url("https://jsonplaceholder.typicode.com/posts/99999")
            3 -> Request.Builder().url("https://httpbin.org/status/401").header("Authorization", "Bearer sample-token-$step")
            4 -> Request.Builder().url("https://jsonplaceholder.typicode.com/comments")
            else -> Request.Builder().url("https://this-host-does-not-exist.invalid/ping")
        }
        try {
            client.newCall(request.build()).execute().use { it.body?.string() }
        } catch (e: java.io.IOException) {
            // Failed calls are the point of the last case: Tracewell shows them as Failed.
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
