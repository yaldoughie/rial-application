package ir.rial.device

import org.junit.Assert.assertEquals
import org.junit.Test

class SenderFilterTest {
    @Test
    fun `country code variants collapse to one thread`() {
        val k = SenderFilter.normalize("+98700717")
        assertEquals(k, SenderFilter.normalize("0098700717"))
        assertEquals(k, SenderFilter.normalize("98700717"))
        assertEquals(k, SenderFilter.normalize("700717"))
    }

    @Test
    fun `mobile numbers with and without prefix match`() {
        assertEquals(SenderFilter.normalize("09121234567"), SenderFilter.normalize("+98 912 123 4567"))
    }

    @Test
    fun `alphanumeric senders are case insensitive`() {
        assertEquals("bankmelli", SenderFilter.normalize("Bank-Melli"))
    }
}
