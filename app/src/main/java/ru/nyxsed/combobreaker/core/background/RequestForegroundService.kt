package ru.nyxsed.combobreaker.core.background

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.Job
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import ru.nyxsed.combobreaker.R
import javax.inject.Inject

/**
 * Runs while long requests do. As a foreground service it keeps the network and the process while
 * the app is in the background; the wake lock keeps the processor on when the screen is off.
 */
@AndroidEntryPoint
class RequestForegroundService : Service() {

    @Inject
    lateinit var work: ForegroundBackgroundWork

    private val scope = MainScope()
    private var watcher: Job? = null
    private var wakeLock: PowerManager.WakeLock? = null
    private var lastStartId = 0

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        lastStartId = startId
        watcher?.cancel()
        if (!enterForeground()) {
            stopSelf(startId)
            return START_NOT_STICKY
        }
        holdProcessor()
        watcher = scope.launch {
            work.active.first { it == 0 }
            finish(startId)
        }
        // The requests die with the process, so there is nothing to restart for.
        return START_NOT_STICKY
    }

    /** Android 15 limits how long a service of this type may run a day. */
    override fun onTimeout(startId: Int, fgsType: Int) {
        watcher?.cancel()
        finish(lastStartId)
    }

    override fun onDestroy() {
        scope.cancel()
        releaseProcessor()
        super.onDestroy()
    }

    private fun finish(startId: Int) {
        releaseProcessor()
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        // A newer start keeps the service: it enters the foreground again.
        stopSelf(startId)
    }

    /** @return `false` when the system does not allow it; the requests then go on without it. */
    private fun enterForeground(): Boolean = try {
        val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
        } else {
            0
        }
        ServiceCompat.startForeground(this, NOTIFICATION_ID, notification(), type)
        true
    } catch (_: IllegalStateException) {
        false
    } catch (_: SecurityException) {
        false
    }

    private fun notification(): Notification {
        getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel(
                CHANNEL_ID,
                getString(R.string.background_channel_name),
                NotificationManager.IMPORTANCE_LOW,
            ),
        )
        // Brings the running app forward as it is.
        val open = packageManager.getLaunchIntentForPackage(packageName)?.let {
            PendingIntent.getActivity(this, 0, it, PendingIntent.FLAG_IMMUTABLE)
        }
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher_monochrome)
            .setContentTitle(getString(R.string.background_notification_title))
            .setContentText(getString(R.string.background_notification_text))
            .setContentIntent(open)
            .setOngoing(true)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .build()
    }

    private fun holdProcessor() {
        val lock = wakeLock ?: getSystemService(PowerManager::class.java)
            .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, WAKE_LOCK_TAG)
            .apply { setReferenceCounted(false) }
            .also { wakeLock = it }
        lock.acquire(WAKE_LOCK_LIMIT_MILLIS)
    }

    private fun releaseProcessor() {
        wakeLock?.takeIf { it.isHeld }?.release()
    }

    private companion object {
        const val CHANNEL_ID = "ai_requests"
        const val NOTIFICATION_ID = 1
        const val WAKE_LOCK_TAG = "ComboBreaker:requests"

        /** Far longer than a batch of requests takes; only a guard against a lock left held. */
        const val WAKE_LOCK_LIMIT_MILLIS = 60 * 60 * 1000L
    }
}
