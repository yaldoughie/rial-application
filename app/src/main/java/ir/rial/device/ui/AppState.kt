package ir.rial.device.ui

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.os.BatteryManager
import android.os.Build
import android.os.PowerManager
import androidx.core.content.ContextCompat
import ir.rial.device.ForwarderService
import ir.rial.device.DepositSync
import ir.rial.device.Prefs
import ir.rial.device.SmsQueue
import java.util.Calendar

/** Immutable snapshot of everything the UI shows; rebuilt every couple of seconds. */
data class UiState(
    val paired: Boolean = false,
    val revoked: Boolean = false,
    val deviceName: String = "",
    val deviceId: String = "",
    val apiUrl: String = "",
    val running: Boolean = false,
    val lastHeartbeat: Long = 0,
    val heartbeatInterval: Long = 60,
    val lastSms: Long = 0,
    val queue: Int = 0,
    val lastError: String = "",
    val smsPerm: Boolean = false,
    val notifPerm: Boolean = true,
    val batteryExempt: Boolean = false,
    val battery: Int = -1,
    val charging: Boolean = false,
    val todayCount: Int = 0,
    val todayMatched: Int = 0,
    val recent: List<SmsQueue.Recent> = emptyList(),
    /** Selected SMS senders (normalized); empty pauses forwarding. */
    val senders: Set<String> = emptySet(),
    val catalogReady: Boolean = false,
) {
    val online: Boolean
        get() = running && !revoked && smsPerm && senders.isNotEmpty() && catalogReady && lastHeartbeat > 0 &&
            System.currentTimeMillis() - lastHeartbeat < heartbeatInterval * 3000
    val ready: Boolean get() = smsPerm && notifPerm && batteryExempt && senders.isNotEmpty() && catalogReady

    companion object {
        fun load(ctx: Context): UiState {
            val p = Prefs(ctx)
            val q = SmsQueue.get(ctx)
            val pairing = p.pairing
            val pm = ctx.getSystemService(Context.POWER_SERVICE) as PowerManager
            val bat = ctx.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
            val level = bat?.let {
                val l = it.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
                val s = it.getIntExtra(BatteryManager.EXTRA_SCALE, 100)
                if (l >= 0 && s > 0) l * 100 / s else -1
            } ?: -1
            val st = bat?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
            val dayStart = Calendar.getInstance().apply {
                set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
            }.timeInMillis
            fun has(perm: String) = ContextCompat.checkSelfPermission(ctx, perm) == PackageManager.PERMISSION_GRANTED
            return UiState(
                paired = p.isPaired,
                revoked = p.revoked,
                deviceName = p.deviceName,
                deviceId = p.deviceId,
                apiUrl = p.apiUrl,
                running = ForwarderService.isRunning,
                lastHeartbeat = p.lastHeartbeatAt,
                heartbeatInterval = p.heartbeatInterval,
                lastSms = p.lastSmsAt,
                queue = q.pendingCount(pairing),
                lastError = p.lastError,
                smsPerm = has(Manifest.permission.RECEIVE_SMS) && has(Manifest.permission.READ_SMS),
                notifPerm = Build.VERSION.SDK_INT < 33 || has(Manifest.permission.POST_NOTIFICATIONS),
                batteryExempt = pm.isIgnoringBatteryOptimizations(ctx.packageName),
                battery = level,
                charging = st == BatteryManager.BATTERY_STATUS_CHARGING || st == BatteryManager.BATTERY_STATUS_FULL,
                todayCount = q.countSince(pairing, dayStart),
                todayMatched = q.countSince(pairing, dayStart, "matched"),
                recent = q.recent(pairing, 15),
                senders = p.allowedSenders,
                catalogReady = DepositSync.catalog(p, pairing)?.hasRules == true,
            )
        }
    }
}
