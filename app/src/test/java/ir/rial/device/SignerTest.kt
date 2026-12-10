package ir.rial.device

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SignerTest {

    /** Expected value produced by backend DeviceSignature::canonical + hash_hmac('sha256', ...). */
    @Test
    fun matchesBackendSignature() {
        val body = """{"messages":[{"body":"واریز 1,250,000"}]}""".toByteArray(Charsets.UTF_8)
        val sig = Signer.sign("s3cr3t-key", "post", "/api/device/sms", 1731400000L, "AbCdEfGhIjKlMnOp_-12", body)
        assertEquals("b335d784ef78b22c99a45bb296cd0c53d3c1bc06952a92db11af8d5f02d2be97", sig)
    }

    @Test
    fun emptyBodyHash() {
        assertEquals(
            "e3b0c44298fc1c149afbf4c8996fb92427ae41e4649b934ca495991b7852b855",
            Signer.sha256Hex(ByteArray(0))
        )
    }

    @Test
    fun nonceFormat() {
        repeat(50) { assertTrue(Regex("^[A-Za-z0-9_-]{16,64}$").matches(Signer.nonce())) }
    }
}
