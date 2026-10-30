package io.github.dirajnaik20.tracewell.android

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import io.github.dirajnaik20.tracewell.App

/** Hosts the shared Tracewell screens. Runs in the host app's process, so it sees its database and logs. */
internal class TracewellActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        val host = createHost(this)
        setContent { App(host) }
    }
}
