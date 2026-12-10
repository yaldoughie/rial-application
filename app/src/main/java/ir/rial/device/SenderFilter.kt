package ir.rial.device

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import androidx.core.content.ContextCompat

/**
 * Allow-list of SMS senders (conversation threads) that may be forwarded to the server.
 * An empty list pauses forwarding. Senders are compared in normalized form,
 * so "+98700717", "0098700717" and "700717" are the same thread.
 */
object SenderFilter {

    data class Thread(val key: String, val address: String, val lastBody: String, val lastDate: Long, val count: Int)

    fun normalize(sender: String): String {
        val s = DepositCatalog.normalize(sender).filter { it.isLetterOrDigit() }
        if (s.isEmpty() || s.any { it.isLetter() }) return s
        var d = s
        if (d.startsWith("00")) d = d.substring(2)
        if (d.startsWith("98") && d.length > 4) d = d.substring(2)
        return d.trimStart('0').ifEmpty { d }
    }

    fun allowed(senders: Set<String>, sender: String): Boolean = normalize(sender) in senders

    fun valid(key: String): Boolean = key.length in 1..40 && key.all { it.isLetterOrDigit() }

    /** SMS inbox grouped by sender, most recent first. */
    fun threads(context: Context, limit: Int = 3000): List<Thread> {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.READ_SMS) != PackageManager.PERMISSION_GRANTED) return emptyList()
        val map = LinkedHashMap<String, Thread>()
        try {
            context.contentResolver.query(
                Uri.parse("content://sms/inbox"),
                arrayOf("address", "body", "date"),
                null, null, "date DESC"
            )?.use { c ->
                var n = 0
                while (c.moveToNext() && n++ < limit) {
                    val addr = c.getString(0) ?: continue
                    val key = normalize(addr)
                    if (key.isEmpty()) continue
                    val cur = map[key]
                    map[key] = cur?.copy(count = cur.count + 1)
                        ?: Thread(key, addr, (c.getString(1) ?: "").replace('\n', ' ').take(140), c.getLong(2), 1)
                }
            }
        } catch (_: SecurityException) {
            return emptyList()
        }
        return map.values.toList()
    }

}
