package ir.rial.device

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/** Restart forwarding after reboot or app update (both are allowed FGS-start exemptions). */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_MY_PACKAGE_REPLACED -> {
                FlushWorker.schedule(context)
                ForwarderService.kick(context)
            }
        }
    }
}
