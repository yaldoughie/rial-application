package ir.rial.device

import org.json.JSONObject
import java.text.Normalizer
import java.util.regex.Pattern

/** Bank pattern data downloaded from the paired server. SMS text is evaluated only here. */
internal class DepositCatalog private constructor(
    val version: String,
    private val patterns: List<Rule>,
    private val blockedPhrases: List<String>,
) {
    data class Deposit(val amount: Long, val patternId: Long)

    private data class Rule(val id: Long, val sender: Pattern, val deposit: Pattern, val amountGroup: Int, val multiplier: Long)

    val hasRules: Boolean get() = patterns.isNotEmpty()

    fun parse(sender: String, body: String): Deposit? {
        if (body.length !in 1..MAX_SMS_LENGTH) return null
        val text = normalize(body)
        val words = phrase(text)
        if ("رمز" in words || blockedPhrases.any(words::contains) || protectedCodes.containsMatchIn(words)) return null
        if (withdrawal.containsMatchIn(text)) return null

        val safeText = balanceField.replace(text) { match -> " ".repeat(match.value.length) }
        val amounts = linkedMapOf<Long, Long>()
        for (rule in patterns) {
            if (!rule.sender.matcher(sender).find() && !rule.sender.matcher(SenderFilter.normalize(sender)).find()) continue
            val match = rule.deposit.matcher(safeText)
            while (match.find()) {
                val value = match.group(rule.amountGroup) ?: continue
                val start = match.start(rule.amountGroup)
                val end = match.end(rule.amountGroup)
                if (!amountFormat.matches(value) || !isDepositAmount(safeText, start, end)) continue
                val amount = value.filter { it in '0'..'9' }.toLongOrNull() ?: continue
                if (amount <= 0 || amount > Long.MAX_VALUE / rule.multiplier) continue
                amounts.putIfAbsent(amount * rule.multiplier, rule.id)
                if (amounts.size > 1) return null
            }
        }
        return amounts.entries.singleOrNull()?.let { Deposit(it.key, it.value) }
    }

    private fun isDepositAmount(text: String, start: Int, end: Int): Boolean {
        val before = text.substring(0, start)
        val after = text.substring(end)
        if (before.lastOrNull()?.let { it.isLetterOrDigit() || it in ",٬/.-" } == true ||
            after.firstOrNull()?.let { it.isDigit() || it in ",٬/.-" } == true) return false
        if (privateField.containsMatchIn(before.substringAfterLast('\n'))) return false
        return positiveMarker.containsMatchIn(before) ||
            (depositMarker.containsMatchIn(text) &&
                (amountLabel.containsMatchIn(before) || currency.containsMatchIn(after)))
    }

    companion object {
        const val PROTOCOL = 2
        private const val MAX_SMS_LENGTH = 2_000
        private val builtInBlocks = listOf(
            "کد تایید", "کدتایید", "کد ورود", "کد فعال سازی", "کدفعالسازی", "کد اعتبارسنجی",
            "کد یک بار مصرف", "کد یکبار مصرف", "کد امنیتی", "کلمه عبور", "گذرواژه", "رمزعبور",
            "verification code", "security code", "login code", "access code", "password",
            "one time code", "one time password", "کد را در اختیار", "این کد را",
        )
        private val protectedCodes = Regex("""(?:^| )(?:o\s*t\s*p|c\s*v\s*v\s*2?|p\s*i\s*n|پین|(?:کد|code) [0-9]{3,8})(?: |$)""")
        private val balanceField = Regex("""(?:مانده|موجودی|balance)[^\n\d]{0,40}[0-9][0-9,٬.]*""")
        private val privateField = Regex("""(?:حساب|کارت|سپرده|شبا|مرجع|پیگیری|تاریخ|زمان|card|account|iban|balance|مانده|موجودی)[\s:：#*×‌]*(?:[+\-][ \t]*)?$""")
        private val withdrawal = Regex("""(?:برداشت|خرید|انتقال از|بدهکار|withdrawal|debit)|(?:^|\n)\s*-\s*\d""")
        private val depositMarker = Regex("""واریز|انتقال\s+به|بستانکار|دریافت|deposit|credit""")
        private val positiveMarker = Regex("""(?:\+|واریز|بستانکار|دریافت|deposit|credit)[ \t:：]*$""")
        private val amountLabel = Regex("""(?:مبلغ|amount)[ \t:：]*$""")
        private val currency = Regex("""^[ \t]*(?:ریال|تومان|rial|toman)""")
        private val amountFormat = Regex("""(?:[0-9]+|[0-9]{1,3}(?:[,٬][0-9]{3})+)""")
        private val patternTokens = Regex("""\\Q.*?\\E|\\.|\[(?:\\.|[^\]\\])*]|\(\?<[a-zA-Z][a-zA-Z0-9]*>|\((?!\?)""", RegexOption.DOT_MATCHES_ALL)
        private val marks = Regex("""[\p{Cf}\p{Mn}ـ]""")
        private val spaces = Regex("""[^\p{L}\p{Nd}]+""")

        fun normalize(text: String): String = Normalizer.normalize(text, Normalizer.Form.NFKC)
            .replace("\r\n", "\n").replace('\r', '\n')
            .replace('\u200c', ' ').replace('\u200d', ' ')
            .replace('أ', 'ا').replace('إ', 'ا')
            .replace('،', '٬')
            .replace(marks, "")
            .map { char ->
                when (char) {
                    'ي', 'ى' -> 'ی'
                    'ك' -> 'ک'
                    in '۰'..'۹', in '٠'..'٩' -> '0' + Character.digit(char, 10)
                    else -> char
                }
            }.joinToString("").lowercase()

        private fun phrase(value: String): String = normalize(value).replace(spaces, " ").trim()

        // Android API 24–25 exposes only the numeric Matcher group accessors.
        private fun amountGroup(pattern: String): Int {
            val captures = patternTokens.findAll(pattern).map { it.value }.filter { it.startsWith('(') }
            val index = captures.indexOfFirst { it == "(?<amount>" }
            require(index >= 0)
            return index + 1
        }

        fun read(data: JSONObject): DepositCatalog {
            require(data.getInt("protocol_version") == PROTOCOL)
            val version = data.getString("catalog_version")
            require(version.matches(Regex("[a-f0-9]{64}")))
            val entries = data.getJSONArray("deposit_patterns")
            val blocked = data.getJSONArray("blocked_phrases")
            require(entries.length() <= 500 && blocked.length() <= 200)
            val rules = List(entries.length()) { index ->
                val entry = entries.getJSONObject(index)
                val id = entry.getLong("id")
                val sender = entry.getString("sender_regex")
                val deposit = entry.getString("deposit_regex")
                require(id in 1..4294967295 && sender.length in 1..255 && deposit.length in 1..500 && "(?<amount>" in deposit)
                val multiplier = when (entry.getString("amount_unit")) {
                    "rial" -> 1L
                    "toman" -> 10L
                    else -> throw IllegalArgumentException("Invalid unit")
                }
                Rule(id, Pattern.compile(sender), Pattern.compile(deposit), amountGroup(deposit), multiplier)
            }
            require(rules.map { it.id }.distinct().size == rules.size)
            val extraBlocks = List(blocked.length()) { index ->
                val value = phrase(blocked.getString(index))
                require(value.length in 2..80)
                value
            }
            return DepositCatalog(version, rules, (builtInBlocks + extraBlocks).distinct())
        }
    }
}
