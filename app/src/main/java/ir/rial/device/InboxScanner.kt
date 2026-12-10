package ir.rial.device

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import androidx.core.content.ContextCompat

/**
 * Catch-up for SMS that arrived while the app was killed or the receiver missed them.
 * The SMSC timestamp supplies the same event reference as the live receiver.
 */
internal object InboxScanner {
    fun scan(context: Context, prefs: Prefs, catalog: DepositCatalog, pairing: String): Int {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.READ_SMS) != PackageManager.PERMISSION_GRANTED) return 0
        val queue = SmsQueue.get(context)
        val since = prefs.lastInboxScan.takeIf { it > 0 } ?: System.currentTimeMillis()
        val senders = prefs.allowedSenders
        if (senders.isEmpty() || prefs.pairing != pairing) return 0
        var newest = since
        var added = 0
        try {
            context.contentResolver.query(
                Uri.parse("content://sms/inbox"),
                arrayOf("address", "body", "date", "date_sent"),
                "date > ?",
                arrayOf(since.toString()),
                "date ASC"
            )?.use { c ->
                while (c.moveToNext()) {
                    if (prefs.pairing != pairing || prefs.allowedSenders != senders) return added
                    val sender = c.getString(0) ?: continue
                    val body = c.getString(1) ?: continue
                    val date = c.getLong(2)
                    val sent = c.getLong(3)
                    val ts = if (sent > 0) sent else date
                    if (date > newest) newest = date
                    if (DepositSync.capture(prefs, queue, catalog, pairing, sender, body, ts)) added++
                }
            }
        } catch (_: SecurityException) {
            return 0
        }
        if (prefs.pairing == pairing && prefs.allowedSenders == senders) {
            prefs.lastInboxScan = newest
            if (added > 0) prefs.lastSmsAt = System.currentTimeMillis()
        }
        return added
    }
}
