package io.github.dirajnaik20.tracewell.android

import android.Manifest
import android.annotation.SuppressLint
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.SystemClock
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import io.github.dirajnaik20.tracewell.Tracewell
import io.github.dirajnaik20.tracewell.capture.AndroidCrashStore
import io.github.dirajnaik20.tracewell.core.CrashRecord
import io.github.dirajnaik20.tracewell.engine.CrashStore
import io.github.dirajnaik20.tracewell.net.NetworkCapture
import io.github.dirajnaik20.tracewell.net.NotificationContent
import io.github.dirajnaik20.tracewell.net.NotificationText
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Shows the latest captured calls, independently of the Tracewell activity. */
internal object NetworkNotifier {
    private const val CHANNEL_ID = "tracewell_network"
    private const val NOTIFICATION_ID = 0x7ACE_0001
    private const val POST_INTERVAL_MS = 1_000L
    private const val PENDING_FLAGS = PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT

    private data class Configuration(val app: Context, val enabled: Boolean)

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val configuration = MutableStateFlow<Configuration?>(null)
    private val refresh = MutableStateFlow(0L)
    private val crashDismissed = MutableStateFlow(false)

    init {
        scope.launch { observe() }
    }

    @Synchronized
    fun start(app: Context) {
        if (!Tracewell.showNotification) return
        configuration.value = Configuration(app, enabled = true)
        refresh.update { it + 1 }
    }

    @Synchronized
    fun stop(app: Context) {
        configuration.value = Configuration(app, enabled = false)
    }

    /** A dismissal from the Logs tab also removes the crash from the notification. */
    fun crashStore(app: Context): CrashStore {
        val store = AndroidCrashStore(app)
        return object : CrashStore by store {
            override fun clear() {
                withoutNotificationErrors { store.clear() }
                crashDismissed.value = true
            }
        }
    }

    fun dismissCrash(app: Context, finish: () -> Unit) {
        scope.launch(Dispatchers.IO) {
            try {
                withoutNotificationErrors { crashStore(app).clear() }
            } finally {
                withoutNotificationErrors(finish)
            }
        }
    }

    private suspend fun observe() {
        var loadedCrash = false
        var savedCrash: CrashRecord? = null
        var lastPostAt: Long? = null
        val store = NetworkCapture.store
        configuration.filterNotNull().collectLatest { (app, enabled) ->
            if (!enabled) {
                withoutNotificationErrors { NotificationManagerCompat.from(app).cancel(NOTIFICATION_ID) }
                return@collectLatest
            }
            if (!loadedCrash) {
                savedCrash = withContext(Dispatchers.IO) {
                    withoutNotificationErrors { AndroidCrashStore(app).last() }
                }
                loadedCrash = true
            }
            var lastContent: NotificationContent? = null
            var published = false
            combine(store.calls, crashDismissed, refresh) { _, _, _ -> Unit }
                .conflate()
                .collect {
                    // Read the store after any wait to send the freshest state, even after a burst.
                    lastPostAt?.let {
                        val remaining = POST_INTERVAL_MS - (SystemClock.elapsedRealtime() - it)
                        if (remaining > 0) delay(remaining)
                    }
                    val content = NotificationText.build(
                        store.snapshot,
                        store.totalSeen,
                        savedCrash.takeUnless { crashDismissed.value },
                    )
                    if (content == null) {
                        if (!published || lastContent != null) {
                            withoutNotificationErrors { NotificationManagerCompat.from(app).cancel(NOTIFICATION_ID) }
                        }
                        published = true
                        lastContent = null
                    } else if (withoutNotificationErrors { canPost(app) } != true) {
                        published = false
                        lastContent = null
                    } else if (!published || lastContent != content) {
                        if (withoutNotificationErrors { post(app, content) } == true) {
                            lastPostAt = SystemClock.elapsedRealtime()
                            published = true
                            lastContent = content
                            delay(POST_INTERVAL_MS)
                        }
                    }
                }
        }
    }

    private fun canPost(app: Context): Boolean =
        Tracewell.showNotification && hasNotificationPermission(app) &&
            NotificationManagerCompat.from(app).areNotificationsEnabled()

    @SuppressLint("MissingPermission") // `canPost` checks POST_NOTIFICATIONS on API 33 and newer.
    private fun post(app: Context, content: NotificationContent): Boolean {
        if (!canPost(app)) return false
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            app.getSystemService(NotificationManager::class.java)?.createNotificationChannel(
                NotificationChannel(CHANNEL_ID, "Tracewell API calls", NotificationManager.IMPORTANCE_LOW).apply {
                    setShowBadge(false)
                },
            )
        }
        val forLogs = content.target == NotificationContent.Target.Logs
        val open = PendingIntent.getActivity(
            app,
            0,
            Intent(app, TracewellActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                .putExtra(TracewellActivity.EXTRA_TAB, if (forLogs) "logs" else "network"),
            PENDING_FLAGS,
        )
        val clear = PendingIntent.getBroadcast(
            app,
            0,
            Intent(app, TracewellNotificationReceiver::class.java).setAction(
                if (forLogs) TracewellNotificationReceiver.DISMISS else TracewellNotificationReceiver.CLEAR,
            ),
            PENDING_FLAGS,
        )
        val notification = NotificationCompat.Builder(app, CHANNEL_ID)
            .setSmallIcon(R.drawable.tracewell_notification)
            .setSubText(app.getString(R.string.tracewell_name))
            .setColor(0xFF005E5F.toInt())
            .setContentTitle(content.title)
            .setContentText(content.text)
            .setContentIntent(open)
            .setCategory(NotificationCompat.CATEGORY_STATUS)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setShowWhen(true)
            .setOngoing(false)
            .addAction(0, "Open", open)
            .addAction(0, if (forLogs) "Dismiss" else "Clear", clear)
        if (content.lines.isNotEmpty()) {
            val inbox = NotificationCompat.InboxStyle()
            content.lines.forEach(inbox::addLine)
            content.summary?.let(inbox::setSummaryText)
            notification.setStyle(inbox)
        }
        NotificationManagerCompat.from(app).notify(NOTIFICATION_ID, notification.build())
        return true
    }
}

internal fun hasNotificationPermission(context: Context): Boolean =
    Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
        ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

internal inline fun <T> withoutNotificationErrors(action: () -> T): T? = try {
    action()
} catch (e: CancellationException) {
    throw e
} catch (_: Exception) {
    null
}
