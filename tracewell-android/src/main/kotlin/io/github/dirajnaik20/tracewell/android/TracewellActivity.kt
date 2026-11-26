package io.github.dirajnaik20.tracewell.android

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import io.github.dirajnaik20.tracewell.App
import io.github.dirajnaik20.tracewell.Tracewell
import io.github.dirajnaik20.tracewell.engine.NotificationControl
import io.github.dirajnaik20.tracewell.ui.components.TracewellTab
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Hosts the shared Tracewell screens. Runs in the host app's process, so it sees its database and logs. */
internal class TracewellActivity : ComponentActivity() {
    private val notificationControl = ActivityNotificationControl()
    private val requestNotificationPermission = registerForActivityResult(ActivityResultContracts.RequestPermission()) {
        notificationControl.refresh()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        val host = createHost(this, notifications = notificationControl.takeIf { Tracewell.showNotification })
        val tab = when (intent.getStringExtra(EXTRA_TAB)) {
            "network" -> TracewellTab.Network
            "logs" -> TracewellTab.Logs
            else -> TracewellTab.Data
        }
        val callId = intent.getLongExtra(EXTRA_CALL_ID, -1L).takeIf { it >= 0 && tab == TracewellTab.Network }
        setContent { App(host, initialTab = tab, initialCallId = callId) }
    }

    override fun onResume() {
        super.onResume()
        notificationControl.refresh()
    }

    private inner class ActivityNotificationControl : NotificationControl {
        private val prompt = MutableStateFlow(false)
        override val needsPrompt = prompt.asStateFlow()
        private val preferences by lazy { getSharedPreferences("tracewell", MODE_PRIVATE) }

        fun refresh() {
            withoutNotificationErrors {
                val granted = hasNotificationPermission(this@TracewellActivity)
                prompt.value = Tracewell.showNotification && !granted && !preferences.getBoolean(PROMPT_DISMISSED, false)
                if (granted && Tracewell.showNotification) NetworkNotifier.start(applicationContext)
            }
        }

        override fun request() {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && prompt.value) {
                withoutNotificationErrors { requestNotificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS) }
            }
        }

        override fun dismissPrompt() {
            prompt.value = false
            withoutNotificationErrors { preferences.edit().putBoolean(PROMPT_DISMISSED, true).apply() }
        }

        override fun openSettings() {
            withoutNotificationErrors {
                val settings = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, packageName)
                } else {
                    Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", packageName, null))
                }
                startActivity(settings)
            }
        }
    }

    companion object {
        const val EXTRA_TAB = "io.github.dirajnaik20.tracewell.extra.TAB"
        const val EXTRA_CALL_ID = "io.github.dirajnaik20.tracewell.extra.CALL_ID"
        private const val PROMPT_DISMISSED = "notification_prompt_dismissed"
    }
}
