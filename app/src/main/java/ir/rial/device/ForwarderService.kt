package ir.rial.device

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.net.ConnectivityManager
import android.net.Network
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.OutOfQuotaPolicy
import androidx.work.WorkManager

/**
 * Long-running foreground service: drains the SMS queue and sends heartbeats so the
 * server keeps this device's cards online.
 */
class ForwarderService : Service() {

    private lateinit var prefs: Prefs
    private val lock = Object()
    @Volatile private var running = false
    @Volatile private var wake = false
    private var worker: Thread? = null
    private var netCallback: ConnectivityManager.NetworkCallback? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        prefs = Prefs(this)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (!prefs.isPaired || prefs.revoked) {
            stopSelf()
            return START_NOT_STICKY
        }
        startInForeground()
        if (!running) {
            running = true
            isRunning = true
            registerNetwork()
            worker = Thread(::loop, "rial-forwarder").also { it.start() }
        }
        poke()
        return START_STICKY
    }

    override fun onDestroy() {
        running = false
        isRunning = false
        poke()
        netCallback?.let { runCatching { getSystemService(ConnectivityManager::class.java).unregisterNetworkCallback(it) } }
        super.onDestroy()
    }

    private fun poke() = synchronized(lock) { wake = true; lock.notifyAll() }

    private fun loop() {
        var backoff = 5_000L
        while (running) {
            var ok = true
            val wl = (getSystemService(POWER_SERVICE) as PowerManager)
                .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "rial:forward")
            wl.acquire(60_000)
            try {
                DepositSync.run(this) { running }
                prefs.lastError = ""
                backoff = 5_000L
            } catch (e: ApiException) {
                ok = false
                prefs.lastError = "${e.code}: ${e.message}"
                if (e.isAuthFailure) {
                    prefs.revoked = true
                    running = false
                    notifyRevoked()
                    ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
                    stopSelf()
                }
            } catch (e: Exception) {
                ok = false
                prefs.lastError = e.message ?: e.javaClass.simpleName
                Log.w(TAG, "loop error", e)
            } finally {
                if (wl.isHeld) wl.release()
            }
            StatusBus.emit()
            if (!running) break
            val wait = if (ok) {
                prefs.heartbeatInterval * 1000
            } else {
                backoff.also { backoff = (backoff * 2).coerceAtMost(120_000) }
            }
            synchronized(lock) {
                if (!wake) lock.wait(wait)
                wake = false
            }
        }
        isRunning = false
    }

    private fun registerNetwork() {
        val cm = getSystemService(ConnectivityManager::class.java)
        val cb = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) = poke()
        }
        runCatching { cm.registerDefaultNetworkCallback(cb); netCallback = cb }
    }

    private fun startInForeground() {
        ensureChannels(this)
        val open = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val n: Notification = NotificationCompat.Builder(this, CH_SERVICE)
            .setSmallIcon(R.drawable.ic_stat)
            .setContentTitle(getString(R.string.notif_title))
            .setContentText(getString(R.string.notif_text, prefs.deviceName))
            .setOngoing(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setContentIntent(open)
            .build()
        val type = if (Build.VERSION.SDK_INT >= 34) ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE else 0
        ServiceCompat.startForeground(this, NOTIF_ID, n, type)
    }

    private fun notifyRevoked() {
        val open = PendingIntent.getActivity(
            this, 1, Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val n = NotificationCompat.Builder(this, CH_ALERT)
            .setSmallIcon(R.drawable.ic_stat)
            .setContentTitle(getString(R.string.revoked_title))
            .setContentText(getString(R.string.revoked_text))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(open)
            .build()
        runCatching { getSystemService(NotificationManager::class.java).notify(NOTIF_ID + 1, n) }
    }

    companion object {
        private const val TAG = "RialForwarder"
        const val NOTIF_ID = 1001
        const val CH_SERVICE = "forwarder"
        const val CH_ALERT = "alerts"

        @Volatile var isRunning = false
            private set

        fun ensureChannels(ctx: Context) {
            if (Build.VERSION.SDK_INT < 26) return
            val nm = ctx.getSystemService(NotificationManager::class.java)
            nm.createNotificationChannel(
                NotificationChannel(CH_SERVICE, ctx.getString(R.string.ch_service), NotificationManager.IMPORTANCE_LOW)
            )
            nm.createNotificationChannel(
                NotificationChannel(CH_ALERT, ctx.getString(R.string.ch_alerts), NotificationManager.IMPORTANCE_HIGH)
            )
        }

        /** Start (or wake) the service. Falls back to expedited work if a background FGS start is refused. */
        fun kick(ctx: Context) {
            val p = Prefs(ctx)
            if (!p.isPaired || p.revoked) return
            try {
                ContextCompat.startForegroundService(ctx, Intent(ctx, ForwarderService::class.java))
            } catch (e: Exception) {
                Log.w(TAG, "FGS start refused, using expedited work", e)
                WorkManager.getInstance(ctx).enqueueUniqueWork(
                    "flush-now", ExistingWorkPolicy.REPLACE,
                    OneTimeWorkRequestBuilder<FlushWorker>()
                        .setExpedited(OutOfQuotaPolicy.RUN_AS_NON_EXPEDITED_WORK_REQUEST)
                        .build()
                )
            }
        }

        fun stop(ctx: Context) {
            ctx.stopService(Intent(ctx, ForwarderService::class.java))
        }
    }
}

/** Tiny in-process signal so the UI can refresh when the service loop completes a round. */
object StatusBus {
    @Volatile var listener: (() -> Unit)? = null
    fun emit() { listener?.invoke() }
}
