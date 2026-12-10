package ir.rial.device

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.provider.Telephony

/** Joins SMS parts and hands selected-sender messages to the local deposit parser. */
class SmsReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Telephony.Sms.Intents.SMS_RECEIVED_ACTION) return
        val parts = Telephony.Sms.Intents.getMessagesFromIntent(intent) ?: return
        if (parts.isEmpty()) return

        val prefs = Prefs(context)
        val pairing = prefs.pairing
        val senders = prefs.allowedSenders
        if (pairing.isEmpty() || prefs.revoked || senders.isEmpty()) return
        val grouped = LinkedHashMap<String, Pair<Long, StringBuilder>>()
        for (p in parts) {
            if (p == null) continue
            val sender = p.displayOriginatingAddress ?: p.originatingAddress ?: continue
            if (!SenderFilter.allowed(senders, sender)) continue
            grouped.getOrPut(sender) { p.timestampMillis to StringBuilder() }
                .second.append(p.displayMessageBody ?: p.messageBody ?: "")
        }

        if (grouped.isEmpty()) return
        val pending = goAsync()
        Thread {
            try {
                val catalog = DepositSync.catalog(prefs, pairing)
                var added = false
                if (catalog != null) {
                    val queue = SmsQueue.get(context)
                    for ((sender, message) in grouped) {
                        if (DepositSync.capture(prefs, queue, catalog, pairing, sender, message.second.toString(), message.first)) added = true
                    }
                }
                if (added) prefs.lastSmsAt = System.currentTimeMillis()
                if (added || catalog == null) ForwarderService.kick(context)
            } finally {
                pending.finish()
            }
        }.start()
    }
}
