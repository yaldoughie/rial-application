package ir.rial.device

import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

/**
 * Mirrors backend/src/Http/Middleware/DeviceSignature.php:
 * hex(HMAC-SHA256(secret, METHOD\nPATH\nTIMESTAMP\nNONCE\nsha256hex(body)))
 */
object Signer {
    private val rnd = SecureRandom()
    private const val NONCE_CHARS = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789_-"

    fun canonical(method: String, path: String, ts: Long, nonce: String, body: ByteArray): String =
        method.uppercase() + "\n" + path + "\n" + ts + "\n" + nonce + "\n" + sha256Hex(body)

    fun sign(secret: String, method: String, path: String, ts: Long, nonce: String, body: ByteArray): String =
        hmac(secret, canonical(method, path, ts, nonce, body))

    fun hmac(secret: String, value: String): String {
        val mac = Mac.getInstance("HmacSHA256")
        mac.init(SecretKeySpec(secret.toByteArray(Charsets.UTF_8), "HmacSHA256"))
        return hex(mac.doFinal(value.toByteArray(Charsets.UTF_8)))
    }

    fun nonce(): String = buildString(32) { repeat(32) { append(NONCE_CHARS[rnd.nextInt(NONCE_CHARS.length)]) } }

    fun sha256Hex(b: ByteArray): String = hex(MessageDigest.getInstance("SHA-256").digest(b))

    private fun hex(b: ByteArray): String {
        val sb = StringBuilder(b.size * 2)
        for (x in b) {
            val v = x.toInt() and 0xff
            sb.append("0123456789abcdef"[v ushr 4]).append("0123456789abcdef"[v and 0x0f])
        }
        return sb.toString()
    }
}
