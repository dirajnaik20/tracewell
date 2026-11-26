package io.github.dirajnaik20.tracewell.android

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import io.github.dirajnaik20.tracewell.net.NetworkCapture

internal class TracewellNotificationReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        withoutNotificationErrors {
            when (intent.action) {
                CLEAR -> NetworkCapture.store.clear()
                DISMISS -> {
                    val pending = goAsync()
                    NetworkNotifier.dismissCrash(context.applicationContext, pending::finish)
                }
                else -> Unit
            }
        }
    }

    companion object {
        const val CLEAR = "io.github.dirajnaik20.tracewell.notification.CLEAR"
        const val DISMISS = "io.github.dirajnaik20.tracewell.notification.DISMISS"
    }
}
