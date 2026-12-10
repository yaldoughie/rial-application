package ir.rial.device

import android.content.Context
import androidx.core.app.NotificationCompat
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ForegroundInfo
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.concurrent.TimeUnit

/**
 * Safety net: every 15 minutes (and on demand when a background FGS start is refused)
 * re-scan the inbox, drain the queue, and try to bring the foreground service back.
 */
class FlushWorker(ctx: Context, params: WorkerParameters) : CoroutineWorker(ctx, params) {

    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        val prefs = Prefs(applicationContext)
        if (!prefs.isPaired || prefs.revoked) return@withContext Result.success()
        try {
            DepositSync.run(applicationContext) { !isStopped }
            if (!ForwarderService.isRunning) ForwarderService.kick(applicationContext)
            Result.success()
        } catch (e: ApiException) {
            if (e.isAuthFailure) {
                prefs.revoked = true
                Result.success()
            } else Result.retry()
        } catch (e: Exception) {
            Result.retry()
        }
    }

    override suspend fun getForegroundInfo(): ForegroundInfo {
        ForwarderService.ensureChannels(applicationContext)
        val n = NotificationCompat.Builder(applicationContext, ForwarderService.CH_SERVICE)
            .setSmallIcon(R.drawable.ic_stat)
            .setContentTitle(applicationContext.getString(R.string.notif_title))
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()
        // Only used below API 31, where expedited work runs as a typeless foreground service.
        return ForegroundInfo(ForwarderService.NOTIF_ID + 2, n)
    }

    companion object {
        fun schedule(ctx: Context) {
            val req = PeriodicWorkRequestBuilder<FlushWorker>(15, TimeUnit.MINUTES)
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                .build()
            WorkManager.getInstance(ctx).enqueueUniquePeriodicWork("periodic-flush", ExistingPeriodicWorkPolicy.KEEP, req)
        }

        fun cancel(ctx: Context) {
            WorkManager.getInstance(ctx).cancelUniqueWork("periodic-flush")
            WorkManager.getInstance(ctx).cancelUniqueWork("flush-now")
        }
    }
}
