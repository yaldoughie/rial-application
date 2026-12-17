package ir.rial.device

import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

class ApiException(val status: Int, val code: String, message: String) : IOException(message) {
    /** Credentials no longer accepted: device revoked/deleted or secret mismatch. */
    val isAuthFailure: Boolean get() = status == 401 && code != "clock_skew" && code != "replay"
    val isClockSkew: Boolean get() = status == 401 && code == "clock_skew"
}

/** Thin client for the Rial device API (backend/src/Modules/Devices/DeviceApiController.php). */
class ApiClient(private val prefs: Prefs) {
    private val secret = prefs.secret
    internal val pairing = if (secret.isEmpty()) "" else Signer.sha256Hex(secret.toByteArray(Charsets.UTF_8))
    private val deviceId = prefs.deviceId
    private val pairedUrl = prefs.apiUrl

    data class PairResult(val deviceId: String, val secret: String, val name: String, val apiUrl: String)

    fun pair(apiUrl: String, code: String, model: String, appVersion: String): PairResult {
        val body = JSONObject()
            .put("code", code.trim().uppercase())
            .put("model", model.take(100))
            .put("app_version", appVersion)
        val data = request(apiUrl.trimEnd('/'), "POST", "/api/device/pair", body.toString(), signed = false)
            as JSONObject
        return PairResult(
            deviceId = data.getString("device_id"),
            secret = data.getString("secret"),
            name = data.optString("name", ""),
            // Keep the URL we actually reached; server's API_URL may be a host the phone can't resolve.
            apiUrl = apiUrl.trimEnd('/'),
        )
    }

    /** Returns server interval (seconds). Also re-syncs clock offset from server_time. */
    fun heartbeat(battery: Int?, charging: Boolean, pending: Int, senders: Set<String>, ready: Boolean, banks: Map<String, String>): Long {
        val body = JSONObject()
            .put("app_version", BuildConfig.VERSION_NAME)
            .put("charging", charging)
            .put("pending_count", pending)
        if (battery != null) body.put("battery", battery)
        // Report the sender filter so the merchant panel can show which threads this phone forwards.
        body.put("protocol_version", DepositCatalog.PROTOCOL)
        body.put("sms_ready", ready)
        body.put("filter_senders", JSONArray(senders.sorted()))
        body.put("sender_banks", JSONObject(banks))
        val sentAt = System.currentTimeMillis() / 1000
        val data = signed("POST", "/api/device/heartbeat", body.toString()) as JSONObject
        val serverTime = data.optLong("server_time", 0)
        if (serverTime > 0) prefs.clockOffset = serverTime - sentAt
        return data.optLong("interval", 60)
    }

    /** Sends a batch; returns ref -> (status, payment_id) for every message the server processed. */
    internal fun sendDeposits(batch: List<SmsQueue.Item>, senders: Set<String>): Map<String, Pair<String, String?>> {
        check(prefs.allowedSenders == senders && batch.all { it.sender in senders })
        val arr = JSONArray()
        for (m in batch) {
            arr.put(
                JSONObject()
                    .put("ref", m.ref)
                    .put("sender", m.sender)
                    .put("amount", m.amount)
                    .put("received_at", m.receivedAt / 1000)
                    .put("pattern_id", m.patternId)
            )
        }
        val data = signed("POST", "/api/device/sms", JSONObject()
            .put("protocol_version", DepositCatalog.PROTOCOL).put("messages", arr).toString()) as JSONObject
        val results = data.optJSONArray("results") ?: return emptyMap()
        val done = HashMap<String, Pair<String, String?>>()
        for (i in 0 until results.length()) {
            val o = results.optJSONObject(i) ?: continue
            val ref = o.optString("ref")
            if (ref.isEmpty()) continue
            val pid = if (o.isNull("payment_id")) null else o.optString("payment_id")
            done[ref] = o.optString("status", "sent") to pid
        }
        return done
    }

    fun config(): JSONObject = signed("GET", "/api/device/config?sender_banks=1", "") as JSONObject

    private fun signed(method: String, path: String, body: String): Any = try {
        request(pairedUrl, method, path, body, signed = true)
    } catch (e: ApiException) {
        if (!e.isClockSkew) throw e
        // Clock drift: request() already re-synced clockOffset from the failed
        // response's Date header, so one retry with a fresh timestamp succeeds.
        request(pairedUrl, method, path, body, signed = true)
    }

    private fun request(base: String, method: String, path: String, body: String, signed: Boolean): Any {
        if (base.isEmpty()) throw ApiException(0, "not_paired", "Not paired")
        val url = URL(base + path)
        if (url.protocol != "https" && !(BuildConfig.DEBUG && url.protocol == "http")) {
            throw ApiException(0, "https_required", "اتصال به سرور باید از طریق HTTPS باشد.")
        }
        if (signed && (pairing.isEmpty() || prefs.pairing != pairing || prefs.revoked)) {
            throw ApiException(0, "pairing_changed", "اتصال دستگاه تغییر کرده است.")
        }
        val conn = url.openConnection() as HttpURLConnection
        try {
            conn.requestMethod = method
            conn.connectTimeout = 15_000
            conn.readTimeout = 30_000
            conn.useCaches = false
            conn.instanceFollowRedirects = false
            conn.setRequestProperty("Accept", "application/json")
            conn.setRequestProperty("User-Agent", "RialDevice/${BuildConfig.VERSION_NAME}")
            val bytes = body.toByteArray(Charsets.UTF_8)
            if (signed) {
                val ts = prefs.now()
                val nonce = Signer.nonce()
                conn.setRequestProperty("X-Device-Id", deviceId)
                conn.setRequestProperty("X-Timestamp", ts.toString())
                conn.setRequestProperty("X-Nonce", nonce)
                conn.setRequestProperty("X-Signature", Signer.sign(secret, method, path.substringBefore('?'), ts, nonce, bytes))
            }
            if (method != "GET") {
                conn.doOutput = true
                conn.setRequestProperty("Content-Type", "application/json; charset=utf-8")
                conn.setFixedLengthStreamingMode(bytes.size)
                conn.outputStream.use { it.write(bytes) }
            }
            val status = conn.responseCode
            // Keep local clock in line with server (Date header) whenever we get one.
            if (signed && conn.date > 0) {
                prefs.clockOffset = conn.date / 1000 - System.currentTimeMillis() / 1000
            }
            val stream = if (status >= 400) conn.errorStream else conn.inputStream
            val text = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() } ?: ""
            val json = try {
                JSONObject(text)
            } catch (e: Exception) {
                throw ApiException(status, "bad_response", "HTTP $status: ${text.take(120)}")
            }
            if (status >= 400 || !json.optBoolean("ok", false)) {
                val err = json.optJSONObject("error")
                throw ApiException(
                    status,
                    err?.optString("code", "error") ?: "error",
                    err?.optString("message", "HTTP $status") ?: "HTTP $status"
                )
            }
            return json.opt("data") ?: JSONObject()
        } finally {
            conn.disconnect()
        }
    }
}
