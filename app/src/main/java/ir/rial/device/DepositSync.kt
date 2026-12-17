package ir.rial.device

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.os.BatteryManager
import android.os.SystemClock
import androidx.core.content.ContextCompat
import org.json.JSONObject

internal object DepositSync {
    private const val REFRESH_AFTER_MS = 15 * 60_000L
    private data class Cached(val pairing: String, val data: String, val catalog: DepositCatalog)
    private data class Heartbeat(val pairing: String, val senders: Set<String>, val ready: Boolean, val banks: Map<String, String>)

    @Volatile private var cached: Cached? = null
    private var catalogPairing = ""
    private var nextRefresh = 0L
    private var lastHeartbeat: Heartbeat? = null
    private var nextHeartbeat = 0L

    fun catalog(prefs: Prefs, pairing: String): DepositCatalog? {
        val data = prefs.catalogData() ?: return null
        if (pairing.isEmpty() || prefs.pairing != pairing) return null
        cached?.let { if (it.pairing == pairing && it.data == data) return it.catalog }
        return runCatching { DepositCatalog.read(JSONObject(data)) }.getOrNull()?.also {
            cached = Cached(pairing, data, it)
        }
    }

    fun capture(
        prefs: Prefs, queue: SmsQueue, catalog: DepositCatalog, pairing: String,
        sender: String, body: String, timestamp: Long,
    ): Boolean {
        val key = SenderFilter.normalize(sender)
        if (prefs.revoked || !SenderFilter.allowed(prefs.allowedSenders, sender)) return false
        val deposit = catalog.parse(sender, body, prefs.senderBanks[key]) ?: return false
        val secret = prefs.secret
        if (secret.isEmpty() || Signer.sha256Hex(secret.toByteArray(Charsets.UTF_8)) != pairing || key !in prefs.allowedSenders) return false
        val receivedAt = timestamp.takeIf { it > 0 && it / 1000 <= prefs.now() + 295 }
            ?: (prefs.now() * 1000)
        val ref = Signer.hmac(secret, "deposit-v2\n$key\n${receivedAt / 1000}\n${DepositCatalog.normalize(body)}")
        return queue.enqueue(pairing, SmsQueue.Item(ref, key, deposit.amount, receivedAt, deposit.patternId))
    }

    /** The worker and foreground service share a single sync and heartbeat per process. */
    @Synchronized
    fun run(context: Context, shouldContinue: () -> Boolean) {
        val prefs = Prefs(context)
        if (!prefs.isPaired || prefs.revoked || !shouldContinue()) return
        val api = ApiClient(prefs)
        val pairing = api.pairing
        if (pairing.isEmpty()) return
        val queue = SmsQueue.get(context)
        val now = SystemClock.elapsedRealtime()
        var catalogError: Exception? = null
        if (catalogPairing != pairing || now >= nextRefresh) {
            try {
                val response = api.config()
                val catalog = DepositCatalog.read(response)
                val data = JSONObject()
                    .put("protocol_version", DepositCatalog.PROTOCOL)
                    .put("catalog_version", catalog.version)
                    .put("deposit_patterns", response.getJSONArray("deposit_patterns"))
                    .put("blocked_phrases", response.getJSONArray("blocked_phrases"))
                    .put("banks", response.optJSONObject("banks") ?: JSONObject())
                prefs.saveCatalog(data, pairing)
                cached = Cached(pairing, data.toString(), catalog)
                catalogPairing = pairing
                nextRefresh = now + REFRESH_AFTER_MS
            } catch (e: Exception) {
                if (e is ApiException && e.isAuthFailure) throw e
                catalogError = e
            }
        }
        if (!shouldContinue() || prefs.pairing != pairing) return
        val senders = prefs.allowedSenders
        val catalog = catalog(prefs, pairing)
        val ready = senders.isNotEmpty() && catalog?.hasRules == true &&
            hasPermission(context, Manifest.permission.RECEIVE_SMS) && hasPermission(context, Manifest.permission.READ_SMS)
        val banks = prefs.senderBanks
        val heartbeat = Heartbeat(pairing, senders, ready, banks)
        queue.discardPending(pairing, senders)
        if (lastHeartbeat != heartbeat || now >= nextHeartbeat) {
            val bm = context.getSystemService(BatteryManager::class.java)
            val level = bm?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)?.takeIf { it in 0..100 }
            val status = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
                ?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
            val charging = status == BatteryManager.BATTERY_STATUS_CHARGING || status == BatteryManager.BATTERY_STATUS_FULL
            prefs.heartbeatInterval = api.heartbeat(level, charging, queue.pendingCount(pairing), senders, ready, banks)
            prefs.lastHeartbeatAt = if (ready) System.currentTimeMillis() else 0
            lastHeartbeat = heartbeat
            nextHeartbeat = now + prefs.heartbeatInterval * 1000
        }
        if (ready) {
            InboxScanner.scan(context, prefs, catalog, pairing)
            while (shouldContinue() && prefs.pairing == pairing && prefs.allowedSenders == senders && prefs.senderBanks == banks) {
                val batch = queue.pending(pairing)
                if (batch.isEmpty()) break
                val allowed = batch.filter { it.sender in senders && catalog.accepts(it.patternId, banks[it.sender]) }
                queue.markSent((batch - allowed.toSet()).associate { it.ref to ("rejected" to null) })
                if (allowed.isEmpty()) continue
                val done = api.sendDeposits(allowed, senders)
                queue.markSent(done)
                if (done.size < allowed.size) break
            }
        }
        queue.prune()
        if (catalogError != null && catalog == null) throw catalogError
    }

    private fun hasPermission(context: Context, permission: String): Boolean =
        ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED
}
