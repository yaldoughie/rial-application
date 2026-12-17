package ir.rial.device

import android.content.Context
import android.content.SharedPreferences
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import org.json.JSONObject
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * App state. The device secret is wrapped with an AES-GCM key held in the Android Keystore,
 * so it never sits in plain text on disk.
 */
class Prefs(context: Context) {
    private val sp: SharedPreferences =
        context.applicationContext.getSharedPreferences("rial_device", Context.MODE_PRIVATE)

    var apiUrl: String
        get() = sp.getString("api_url", "") ?: ""
        set(v) = sp.edit().putString("api_url", v.trimEnd('/')).apply()

    var deviceId: String
        get() = sp.getString("device_id", "") ?: ""
        set(v) = sp.edit().putString("device_id", v).apply()

    var deviceName: String
        get() = sp.getString("device_name", "") ?: ""
        set(v) = sp.edit().putString("device_name", v).apply()

    var secret: String
        get() = sp.getString("secret_enc", null)?.let { decrypt(it) } ?: ""
        set(v) = sp.edit().putString("secret_enc", encrypt(v)).apply()

    /** server_time - local_time, seconds. */
    var clockOffset: Long
        get() = sp.getLong("clock_offset", 0)
        set(v) = sp.edit().putLong("clock_offset", v).apply()

    /** Newest inbox SMS date (ms) already enqueued by InboxScanner. */
    var lastInboxScan: Long
        get() = sp.getLong("last_inbox_scan", 0)
        set(v) = sp.edit().putLong("last_inbox_scan", v).apply()

    var heartbeatInterval: Long
        get() = sp.getLong("hb_interval", 60)
        set(v) = sp.edit().putLong("hb_interval", v.coerceIn(15, 600)).apply()

    var lastHeartbeatAt: Long
        get() = sp.getLong("last_hb", 0)
        set(v) = sp.edit().putLong("last_hb", v).apply()

    var lastSmsAt: Long
        get() = sp.getLong("last_sms", 0)
        set(v) = sp.edit().putLong("last_sms", v).apply()

    var lastError: String
        get() = sp.getString("last_error", "") ?: ""
        set(v) = sp.edit().putString("last_error", v).apply()

    /**
     * SMS senders allowed to be forwarded, already in SenderFilter.normalize() form. Empty pauses forwarding.
     */
    val allowedSenders: Set<String>
        get() = sp.getStringSet("allowed_senders", emptySet()).orEmpty()
            .map(DepositCatalog::normalize).filter(SenderFilter::valid).take(100).toSet()

    val senderBanks: Map<String, String>
        get() {
            val data = org.json.JSONObject(sp.getString("sender_banks", "{}") ?: "{}")
            return data.keys().asSequence().associateWith { data.getString(it) }
        }

    fun saveSenderBanks(assignments: Map<String, String>) {
        val edit = sp.edit()
            .putStringSet("allowed_senders", assignments.keys.toSet())
            .putString("sender_banks", org.json.JSONObject(assignments).toString())
        if (allowedSenders.isEmpty()) edit.putLong("last_inbox_scan", System.currentTimeMillis())
        edit.apply()
    }

    /** Server rejected our credentials (device revoked / deleted). Needs re-pairing. */
    var revoked: Boolean
        get() = sp.getBoolean("revoked", false)
        set(v) = sp.edit().putBoolean("revoked", v).apply()

    val isPaired: Boolean get() = deviceId.isNotEmpty() && apiUrl.isNotEmpty() && secret.isNotEmpty()

    val pairing: String get() {
        val key = secret
        return if (key.isEmpty()) "" else Signer.sha256Hex(key.toByteArray(Charsets.UTF_8))
    }

    fun catalogData(): String? = sp.getString("deposit_catalog", null)

    fun saveCatalog(data: JSONObject, pairing: String) {
        if (pairing != this.pairing) return
        sp.edit().putString("deposit_catalog", data.toString()).apply()
    }

    fun now(): Long = System.currentTimeMillis() / 1000 + clockOffset

    fun clearPairing() {
        sp.edit()
            .remove("device_id").remove("device_name").remove("secret_enc")
            .remove("revoked").remove("last_error").remove("last_hb").remove("clock_offset")
            .remove("deposit_catalog").remove("allowed_senders").remove("sender_banks").remove("last_inbox_scan").remove("last_sms")
            .apply()
    }

    // ---- Keystore wrapping ----

    private fun key(): SecretKey {
        val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (ks.getKey(KEY_ALIAS, null) as? SecretKey)?.let { return it }
        val gen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        gen.init(
            KeyGenParameterSpec.Builder(KEY_ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build()
        )
        return gen.generateKey()
    }

    private fun encrypt(plain: String): String {
        val c = Cipher.getInstance("AES/GCM/NoPadding")
        c.init(Cipher.ENCRYPT_MODE, key())
        val out = c.iv + c.doFinal(plain.toByteArray(Charsets.UTF_8))
        return Base64.encodeToString(out, Base64.NO_WRAP)
    }

    private fun decrypt(enc: String): String? = try {
        val raw = Base64.decode(enc, Base64.NO_WRAP)
        val c = Cipher.getInstance("AES/GCM/NoPadding")
        c.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, raw, 0, 12))
        String(c.doFinal(raw, 12, raw.size - 12), Charsets.UTF_8)
    } catch (e: Exception) {
        null
    }

    companion object {
        private const val KEY_ALIAS = "rial_device_secret"
    }
}
