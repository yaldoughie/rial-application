package ir.rial.device

import androidx.test.ext.junit.runners.AndroidJUnit4
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [36])
class DepositCatalogTest {
    private fun rule(id: Int, sender: String, regex: String, unit: String = "rial") =
        JSONObject().put("id", id).put("sender_regex", sender).put("deposit_regex", regex).put("amount_unit", unit)

    private fun config(vararg rules: JSONObject) = JSONObject()
        .put("protocol_version", 2)
        .put("catalog_version", "a".repeat(64))
        .put("deposit_patterns", JSONArray(rules.toList()))
        .put("blocked_phrases", JSONArray(listOf("عبارت محرمانه")))

    private val rialRule = rule(1, ".*", """واریز\s*[:：]?\s*(?<amount>[\d,٬]+)""")

    @Test
    fun requiresSelectedSenders() {
        assertFalse(SenderFilter.allowed(emptySet(), "700717"))
        assertFalse(SenderFilter.allowed(setOf("700718"), "700717"))
        assertTrue(SenderFilter.allowed(setOf("700717"), "+۹۸۷۰۰۷۱۷"))
    }

    @Test
    fun rialAndTomanDepositsExposeOnlyAmountAndPattern() {
        val tomanRule = rule(2, "BluBank", """بلو\s+واریز\s+(?<amount>[\d,٬]+)\s+تومان""", "toman")
        val catalog = DepositCatalog.read(config(tomanRule, rule(1, "700717", rialRule.getString("deposit_regex"))))

        assertEquals(DepositCatalog.Deposit(1_250_730, 1),
            catalog.parse("+98700717", "بانک نمونه\r\nواريز: ۱٬۲۵۰٬۷۳۰ ریال\nحساب: 12345678\nمانده: 98,765,432"))
        assertEquals(DepositCatalog.Deposit(1_250_730, 2),
            catalog.parse("BluBank", "بلو واریز ١٢٥،٠٧٣ تومان"))
    }

    @Test
    fun blocksCredentialMessagesEvenWhenADepositRuleMatches() {
        val catalog = DepositCatalog.read(config(rialRule))
        for (marker in listOf("رمز دوم‌پویا", "ر\u200fمز", "رمز پويا", "رمز دوم", "CVV2", "O.T.P", "كد تأیید",
            "verification code", "عبارت محرمانه", "کد: 123456")) {
            assertNull(marker, catalog.parse("700717", "واریز ۱۲۵۰۰۰\n$marker"))
        }
    }

    @Test
    fun rejectsBalancesWithdrawalsIdentifiersAndAmbiguity() {
        val noContext = rule(2, ".*", """(?<amount>[\d,٬]+)""")
        val catalog = DepositCatalog.read(config(rialRule, noContext))
        for (body in listOf("مانده: 98,765,432", "واریز\nمانده: 1,000 ریال", "برداشت +10,000",
            "واریز\nشماره حساب 12345678 ریال", "واریز 5,000\nواریز 8,000", "واریز 15.000 ریال",
            "شماره پیگیری 12345678")) {
            assertNull(body, catalog.parse("700717", body))
        }
    }

    @Test
    fun rejectsMalformedCatalogAtomically() {
        assertThrows(IllegalArgumentException::class.java) {
            DepositCatalog.read(config(rialRule, rule(2, ".*", """(?<amount>[0-9+""")))
        }
    }

    @Test
    fun supportsNamedAmountAfterOtherCaptureGroups() {
        val rule = rule(3, ".*", """(بانک)(?: نمونه)\s+واریز\s+(?<amount>[\d,٬]+)(?:\s+ریال)?""")
        val catalog = DepositCatalog.read(config(rule))
        assertEquals(DepositCatalog.Deposit(125_000, 3), catalog.parse("700717", "بانک نمونه واریز ۱۲۵٬۰۰۰ ریال"))
    }

    @Test
    fun selectedBankAcceptsNewSendersAndRejectsOtherBanks() {
        val refah = rule(7, "^old-sender$", """(?m)^کارت(?<amount>[0-9,]+)\+$""")
            .put("bank_code", "refah").put("requires_bank", true)
        val catalog = DepositCatalog.read(config(refah))
        val body = "بانک رفاه\nحساب123456\nکارت1,430,000+\nمانده1,535,783"
        assertEquals(DepositCatalog.Deposit(1_430_000, 7), catalog.parse("new-sender", body, "refah"))
        assertNull(catalog.parse("old-sender", body))
        assertNull(catalog.parse("new-sender", body, "mellat"))
        assertNull(catalog.parse("new-sender", "برداشت\n$body", "refah"))
    }
}
