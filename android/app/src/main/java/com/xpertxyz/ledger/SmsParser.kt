package com.xpertxyz.ledger

import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

/**
 * One transaction read out of a bank SMS.
 *
 * Pure Kotlin on purpose — no Android import anywhere in this file — so the whole parser runs
 * under a plain JVM test against a corpus of real message shapes. The bridge that reads the
 * inbox is [SmsBridge]; this only ever sees strings.
 */
data class SmsTxn(
    val amount: Double,
    val debit: Boolean,
    /** The counterparty as the SMS names it — "ZOMATO", "q1234567@ybl" — or "" when it names none. */
    val merchant: String,
    /** "HDFC Bank", "SBI Card" …, or the sender header when the text does not say. */
    val bank: String,
    /** Last digits of the account or card, "" when absent. */
    val account: String,
    /** UPI / IMPS / transaction reference, "" when absent. What deduplicates a bank + wallet pair. */
    val ref: String,
    /** yyyy-MM-dd: the date in the text when there is a plausible one, else the day the SMS arrived. */
    val date: String,
    /** upi | card | atm | transfer | bank */
    val kind: String,
    /** A bank-account debit that pays a credit card bill — the card's own spends are already listed. */
    val cardBill: Boolean,
)

/**
 * Indian transactional SMS are DLT-registered templates: a currency, a verb, an account tail,
 * a counterparty and a reference, in a handful of orderings per bank. That is regular enough
 * for regexes and a test corpus, and deterministic in a way a model is not; the one hard part —
 * which household category "q1234567@ybl" is — no model knows either, so it lives in
 * [SmsCategorizer] as a learned map instead.
 *
 * ponytail: a hand-kept keyword list, tuned on the corpus in SmsParserTest. Add a phrase there
 * first, then here. The upgrade path if the miss rate on real phones ever justifies it is the
 * ML Kit GenAI Prompt API (Gemini Nano) behind the same [parse] signature.
 */
object SmsParser {

    private val IC = RegexOption.IGNORE_CASE

    /** Phone numbers never send bank alerts; DLT headers look like VM-HDFCBK or AD-HDFCBK-S. */
    private val PHONE_SENDER = Regex("""^\+?[\d\s\-()]{7,}$""")
    private val PROMO_SENDER = Regex("""-P$""", IC)

    /**
     * Anything that is about money without being money that moved: one-time passwords (which
     * quote the amount they protect), bills that are due, requests, failures, future debits,
     * balances, and every flavour of marketing. Checked before anything else.
     */
    private val NOT_A_TXN = Regex(
        """\b(?:otp|one[\s-]?time[\s-]?password|verification code|passcode|will be (?:debited|deducted|charged|credited)|would be debited|shall be debited|is due|due on|due by|due date|payment due|min(?:imum)?\.? (?:amt |amount )?due|total (?:amt |amount )?due|overdue|reminder|has requested|requested|collect request|declined|failed|unsuccessful|could not be processed|not (?:been )?processed|expir\w*|offer\w*|discount|% ?off|cashback|voucher|coupon|win\b|congrat\w*|limited period|hurry|apply now|shop now|statement|low balance|insufficient|pre-?approved|loan of|eligible|invest now|earn up ?to|order(?:ed)?\b|booking|booked|ticket|shipped|delivered|invoice|renew\w*)\b""",
        IC,
    )

    /**
     * Every way the amount is written, in one pass so matches come back in text order:
     *   1. `Rs.1,23,456.00` / `INR 450` / `₹99`      — currency first, the usual shape
     *   2. `500.00 INR`                                — currency after
     *   3. `debited by 250.0`                          — SBI's UPI alert carries no currency at all
     * The lakh grouping (1,23,456) means commas can sit anywhere, so they are simply removed.
     */
    private val AMOUNT = Regex(
        """(?:(?<![a-z])(?:inr|rs\.?|₹|rupees)\s*:?\s*(\d[\d,]*(?:\.\d{1,2})?)|(?<!\w)(\d[\d,]*(?:\.\d{1,2})?)\s*(?:inr|rs\.?)\b|(?:debited|credited|paid|spent|sent|received|withdrawn)\s+(?:by|for|with|of)?\s*(\d[\d,]*(?:\.\d{1,2})?)(?![-/\d]))""",
        IC,
    )

    /** The words that mark a number as a balance or a limit, not the transaction. */
    private val BALANCE_BEFORE = Regex("""(?:bal\w*|limit|lmt|avl\w*|available|total|due|outstanding|min\w*|o/s|clear|ledger)[^\d]{0,24}$""", IC)

    private val STRONG_DEBIT = Regex(
        """\b(?:debited|spent|withdrawn|withdrawal|sent|deducted|charged|transferred from|trf to|used for|has been used|usage of|paid to|paid from|payment made|purchase of|purchased|using(?: your)?(?: [a-z]+){0,4} card)\b""",
        IC,
    )
    private val WEAK_DEBIT = Regex("""\b(?:paid|payment|txn of|transaction of|purchase|spend)\b""", IC)
    private val CREDIT = Regex("""\b(?:credited|received|deposited|refund\w*|revers\w*|transferred to your|added to your)\b""", IC)
    /** Money coming back is never an expense, whichever verb the bank reached for first. */
    private val MONEY_BACK = Regex("""\b(?:refund\w*|revers\w*|chargeback)\b""", IC)

    /** Something a bank would say. Keeps "paid Rs 500 for your order" from a shop out. */
    private val BANK_ANCHOR = Regex("""\b(?:a/c|ac|acct|account|card|wallet|upi|vpa|neft|imps|rtgs|atm|bank)\b|@""", IC)

    private val ATM = Regex("""\batm\b|withdraw""", IC)
    private val CARD_SPEND = Regex(
        """(?:spent|used|using|usage|purchase|txn|transaction|charged|swiped?)\b.{0,50}?\bcard\b|\bcard\b.{0,60}?(?:spent|used|usage|for (?:rs|inr|₹)|purchase|txn|transaction)""",
        IC,
    )
    private val HAS_CARD = Regex("""\bcard\b""", IC)
    private val HAS_ACCOUNT = Regex("""\b(?:a/c|ac|acct|account)\b""", IC)
    private val UPI = Regex("""\bupi\b|\bvpa\b|@""", IC)
    private val TRANSFER = Regex("""\b(?:neft|imps|rtgs)\b""", IC)
    private val CARD_BILL = Regex("""credit\s*card|creditcard|card\s*bill|cc\s*bill|card\s*payment|cc\s*payment|cardpayment""", IC)

    private val ACCOUNT = Regex(
        """\b(?:a/c|ac|acct|account|card|a\.c)\.?\s*(?:no\.?|number|#)?\s*[:\-]?\s*(?:ending(?: with| in)?|end(?:ing)?)?\s*(?:[xX*.]+\s*)?(\d{3,6})\b""",
        IC,
    )
    /** `from HDFC Bank XX1234` — masked digits with no a/c word in front of them. */
    private val ACCOUNT_MASKED = Regex("""(?:x{2,}|\*{2,}|\.{2,})(\d{3,6})\b""", IC)
    private val REF = Regex(
        """\b(?:ref(?:erence)?\.?\s*(?:no\.?|number|#|id)?|refno|utr|rrn|txn\s*(?:id|no\.?|number)|transaction\s*(?:id|no\.?|number)|upi\s*ref\.?(?:\s*no\.?)?|imps\s*ref\.?(?:\s*no\.?)?)\s*[:.\-#]?\s*([A-Za-z0-9]{6,22})\b""",
        IC,
    )
    /** ICICI writes the reference as `UPI:123456789012` with no word in between. */
    private val REF_BARE = Regex("""\bupi:\s*(\d{6,22})\b""", IC)

    // ── The counterparty ─────────────────────────────────────────────────────────────
    /** `UPI/P2M/123456789012/ZOMATO`, `Info: UPI-123456789012-AMAZON PAY`, `to:UPI/1234/x@ybl` */
    private val UPI_INFO = Regex("""upi[/\-](?:p2m|p2a|dr|cr)?[/\-]?\d{6,}[/\-]([^/\n,;]{2,40})""", IC)
    /** ICICI: `debited for Rs 450.00 on 12-Sep-26; SWIGGY credited.` */
    private val NAME_THEN_CREDITED = Regex("""[;:,]\s*([A-Za-z0-9][A-Za-z0-9 .&'\-@]{1,40}?)\s+credited\b""", IC)
    /** Axis: `INR 2,499.00 12-09-26 14:10:00 FLIPKART Avl Lmt` — the name sits after the timestamp. */
    private val TIME_THEN_NAME = Regex("""\d{1,2}:\d{2}(?::\d{2})?\s+(?:ist\s+)?([A-Za-z][A-Za-z0-9 .&'\-]{1,40}?)\s+(?:avl|bal|sms|not|if|ref|call|upi|info|txn)\b""", IC)
    /**
     * `to VPA swiggy@ybl`, `at AMAZON on`, `towards UPI-ZOMATO`, then `on AMAZON` (ICICI) and
     * `for NETFLIX` as a second pass — "on" and "for" also introduce dates, amounts and the
     * card the money left, so they only get a turn when nothing better named the merchant.
     */
    private val TO_AT = Regex("""\b(?:to|at|towards|in favou?r of|info)\b(?=\s*[:\-]?\s*(?:vpa\s+)?([A-Za-z0-9][A-Za-z0-9@._&'\-]*(?:\s+[A-Za-z0-9@._&'\-]+){0,4}))""", IC)
    private val ON_FOR = Regex("""\b(?:on|for)\b(?=\s*[:\-]?\s*(?:vpa\s+)?([A-Za-z0-9][A-Za-z0-9@._&'\-]*(?:\s+[A-Za-z0-9@._&'\-]+){0,4}))""", IC)
    private val VPA = Regex("""\b([a-z0-9][a-z0-9.\-_]{1,40}@[a-z][a-z0-9]{1,20})\b""", IC)

    private val NAME_PREFIX = Regex("""^(?:upi|vpa|p2m|p2a|dr|cr)[/\-:\s]+""", IC)
    /** Where a name stops and the rest of the template resumes. */
    private val NAME_STOP = Regex(
        """\s+(?:on \d|dt \d|(?:rs|inr|₹)\.? ?\d|(?:sms|not you|not done|if not|call|ref\w*|refno|dt|dated|via|using|avl\w*|bal\w*|info|txn|trxn|upi|imps|neft|from|thru|through|towards|for (?:rs|inr|₹)|of (?:rs|inr|₹)|is|has|was|a/c|acct|account|linked|credited|debited|spent)\b).*$""",
        IC,
    )
    private val NAME_JUNK_FIRST = setOf(
        "rs", "inr", "your", "you", "a/c", "ac", "acct", "account", "the", "a", "an", "date", "dt", "ref",
        "mob", "mobile", "vpa", "txn", "trxn", "transaction", "upi", "self", "card", "cardmember", "bank",
        "pay", "payment", "this", "that", "it", "block", "dispute", "report", "info", "avl", "bal", "balance",
        "atm", "pos", "cash", "amt", "amount", "to", "at", "on", "for", "towards", "from", "of", "in", "by",
        "with", "and", "via", "using", "thru", "through", "dear", "hi", "hello",
    )
    /** The thing the money left, captured where the merchant should have been. */
    private val NAME_IS_SOURCE = Regex("""\b(?:debit card|bank card|credit card|card (?:x+\d|ending|no|number|\*)|a/c|acct|account|wallet)\b""", IC)
    private val TRAILING_WORD = Regex("""\s+(?:on|at|to|for|from|of|in|by|with|and)$""", IC)

    private val BANKS: List<Pair<Regex, String>> = listOf(
        Regex("""hdfc""", IC) to "HDFC Bank",
        Regex("""icici""", IC) to "ICICI Bank",
        Regex("""sbi ?card|sbicard""", IC) to "SBI Card",
        Regex("""\bsbi\b|state bank""", IC) to "SBI",
        Regex("""axis""", IC) to "Axis Bank",
        Regex("""kotak""", IC) to "Kotak",
        Regex("""\bpnb\b|punjab national""", IC) to "PNB",
        Regex("""bank of baroda|\bbob\b""", IC) to "Bank of Baroda",
        Regex("""idfc""", IC) to "IDFC FIRST",
        Regex("""yes ?bank|yesbnk""", IC) to "Yes Bank",
        Regex("""indusind|indusb""", IC) to "IndusInd",
        Regex("""federal|fedbnk""", IC) to "Federal Bank",
        Regex("""au small|au bank|aubank|ausfb""", IC) to "AU Bank",
        Regex("""paytm""", IC) to "Paytm",
        Regex("""amex|american express""", IC) to "Amex",
        Regex("""canara|canbnk""", IC) to "Canara Bank",
        Regex("""union bank|unionb""", IC) to "Union Bank",
        Regex("""bank of india|\bboi\b""", IC) to "Bank of India",
        Regex("""\bidbi\b""", IC) to "IDBI",
        Regex("""\brbl\b""", IC) to "RBL",
        Regex("""\bciti""", IC) to "Citi",
        Regex("""hsbc""", IC) to "HSBC",
        Regex("""standard chartered|\bscb\b""", IC) to "Standard Chartered",
        Regex("""\biob\b|indian overseas""", IC) to "IOB",
        Regex("""\buco\b""", IC) to "UCO Bank",
        Regex("""indian bank|indbnk""", IC) to "Indian Bank",
        Regex("""onecard|onecrd""", IC) to "OneCard",
        Regex("""airtel payments|airtel bank|airbnk""", IC) to "Airtel Payments Bank",
    )

    // ── Dates in the text ──────────────────────────────────────────────────────────────
    private val D_M_Y = Regex("""\b(\d{1,2})[-/.](\d{1,2})[-/.](\d{2}|\d{4})\b""")
    private val ISO = Regex("""\b(\d{4})-(\d{2})-(\d{2})\b""")
    private val D_MON_Y = Regex("""\b(\d{1,2})[-\s]?([A-Za-z]{3,9})[-\s,]*(\d{2}|\d{4})\b""", IC)
    private val MON_D_Y = Regex("""\b([A-Za-z]{3,9})\s+(\d{1,2}),?\s+(\d{4})\b""", IC)
    private val MONTHS = listOf("jan", "feb", "mar", "apr", "may", "jun", "jul", "aug", "sep", "oct", "nov", "dec")

    /** How far a date in the text may sit from the SMS timestamp before it is taken for a reference number. */
    private const val DATE_SLACK_BEFORE_MS = 45L * 86_400_000L
    private const val DATE_SLACK_AFTER_MS = 2L * 86_400_000L

    /**
     * @param sender the header the SMS came from ("VM-HDFCBK", "+919876543210")
     * @param body   the text
     * @param at     when it arrived, epoch millis
     * @return the transaction, or null when this is not one
     */
    fun parse(sender: String, body: String, at: Long): SmsTxn? {
        val s = sender.trim()
        if (s.isEmpty() || PHONE_SENDER.matches(s) || PROMO_SENDER.containsMatchIn(s)) return null
        val t = body.replace(' ', ' ').trim()
        if (t.length < 20 || NOT_A_TXN.containsMatchIn(t)) return null

        val amount = amountOf(t) ?: return null
        val debit = directionOf(t) ?: return null
        if (!BANK_ANCHOR.containsMatchIn(t)) return null

        val card = CARD_SPEND.containsMatchIn(t) || (HAS_CARD.containsMatchIn(t) && !HAS_ACCOUNT.containsMatchIn(t))
        val kind = when {
            ATM.containsMatchIn(t) -> "atm"
            card -> "card"
            UPI.containsMatchIn(t) -> "upi"
            TRANSFER.containsMatchIn(t) -> "transfer"
            else -> "bank"
        }
        return SmsTxn(
            amount = amount,
            debit = debit,
            merchant = merchantOf(t),
            bank = bankOf(t, s),
            account = (ACCOUNT.find(t) ?: ACCOUNT_MASKED.find(t))?.groupValues?.get(1)?.takeLast(4) ?: "",
            ref = (REF.find(t) ?: REF_BARE.find(t))?.groupValues?.get(1) ?: "",
            date = dateOf(t, at),
            kind = kind,
            cardBill = debit && !card && CARD_BILL.containsMatchIn(t),
        )
    }

    /** The first amount that is not introduced as a balance or a limit. */
    internal fun amountOf(t: String): Double? {
        for (m in AMOUNT.findAll(t)) {
            val raw = m.groupValues.drop(1).firstOrNull { it.isNotEmpty() } ?: continue
            val before = t.substring(maxOf(0, m.range.first - 30), m.range.first)
            if (BALANCE_BEFORE.containsMatchIn(before)) continue
            val v = raw.replace(",", "").toDoubleOrNull() ?: continue
            if (v <= 0.0 || v >= 100_000_000.0) continue
            return v
        }
        return null
    }

    /**
     * true = debit, false = credit, null = neither, so not a transaction.
     *
     * A strong debit verb before any credit verb wins ("Rs 500 debited … and credited to
     * ZOMATO"). Otherwise any credit verb wins, which is what makes "Payment of Rs 15,000
     * received towards your card" a credit despite the "payment". Weak debit words only count
     * when nothing else does.
     */
    internal fun directionOf(t: String): Boolean? {
        if (MONEY_BACK.containsMatchIn(t)) return false
        val sd = STRONG_DEBIT.find(t)?.range?.first
        val cr = CREDIT.find(t)?.range?.first
        return when {
            sd != null && (cr == null || sd < cr) -> true
            cr != null -> false
            sd != null || WEAK_DEBIT.containsMatchIn(t) -> true
            else -> null
        }
    }

    internal fun merchantOf(t: String): String {
        UPI_INFO.find(t)?.let { clean(it.groupValues[1])?.let { n -> return n } }
        NAME_THEN_CREDITED.find(t)?.let { clean(it.groupValues[1])?.let { n -> return n } }
        TIME_THEN_NAME.find(t)?.let { clean(it.groupValues[1])?.let { n -> return n } }
        for (m in TO_AT.findAll(t)) clean(m.groupValues[1])?.let { return it }
        for (m in ON_FOR.findAll(t)) clean(m.groupValues[1])?.let { return it }
        VPA.find(t)?.let { return it.groupValues[1] }
        return ""
    }

    /** Trim a captured name back to the name, or null when what was captured is not one. */
    private fun clean(raw: String): String? {
        var n = raw.replace(NAME_PREFIX, "")
        n = n.replace(NAME_STOP, "")
        // A sentence boundary: a dot followed by space or the end, or any of these. Not a bare
        // dot, which "Amazon.in" and "rahul.k@okicici" both carry.
        n = n.split(Regex("""[,;:(\n]|\.(?:\s|$)"""))[0]
        n = n.trim { !it.isLetterOrDigit() && it != '@' }.replace(Regex("""\s+"""), " ").replace(TRAILING_WORD, "")
        if (n.length < 2 || n.length > 40) return null
        if (n.first().isDigit() && !n.contains('@')) return null            // a phone number or a date
        if (n.lowercase().split(' ')[0] in NAME_JUNK_FIRST) return null
        if (NAME_IS_SOURCE.containsMatchIn(n)) return null
        return n
    }

    private val HEADERS = listOf(
        "HDFC" to "HDFC Bank", "ICICI" to "ICICI Bank", "SBICRD" to "SBI Card", "SBI" to "SBI", "AXIS" to "Axis Bank",
        "KOTAK" to "Kotak", "PNB" to "PNB", "BOB" to "Bank of Baroda", "IDFC" to "IDFC FIRST", "YES" to "Yes Bank",
        "INDUS" to "IndusInd", "FED" to "Federal Bank", "AUBANK" to "AU Bank", "AUSFB" to "AU Bank", "PAYTM" to "Paytm",
        "PYTM" to "Paytm", "AMEX" to "Amex", "CANBNK" to "Canara Bank", "UNION" to "Union Bank", "BOI" to "Bank of India",
        "IDBI" to "IDBI", "RBL" to "RBL", "CITI" to "Citi", "HSBC" to "HSBC", "SCB" to "Standard Chartered", "IOB" to "IOB",
        "UCO" to "UCO Bank", "INDBNK" to "Indian Bank", "ONECRD" to "OneCard", "AIRBNK" to "Airtel Payments Bank",
    )

    private val VPA_HANDLE = Regex("""@[a-z0-9]+""", IC)

    private fun bankOf(t: String, sender: String): String {
        // The header names who sent it, which is the bank the money left. Headers have no
        // word boundaries to anchor on — VM-HDFCBK, JD-SBIUPI, AD-ICICIB-S — so plain contains.
        val head = sender.uppercase().removeSuffix("-S").removeSuffix("-T").removeSuffix("-G").substringAfter('-')
        for ((key, name) in HEADERS) if (head.contains(key)) return name
        // Then the text, minus VPA handles: swiggy@axisbank names Swiggy's bank, not yours.
        val plain = t.replace(VPA_HANDLE, "")
        for ((rx, name) in BANKS) if (rx.containsMatchIn(plain)) return name
        return head
    }

    /**
     * The date the bank wrote, if there is one close enough to the SMS to be a date at all.
     * Indian order, day first; two-digit years are 20xx. Anything else is the day it arrived.
     */
    internal fun dateOf(t: String, at: Long): String {
        val found = ArrayList<Pair<Int, Long>>()   // position → epoch ms
        for (m in ISO.findAll(t)) ymd(m.groupValues[1].toInt(), m.groupValues[2].toInt(), m.groupValues[3].toInt())?.let { found += m.range.first to it }
        for (m in D_M_Y.findAll(t)) ymd(year(m.groupValues[3]), m.groupValues[2].toInt(), m.groupValues[1].toInt())?.let { found += m.range.first to it }
        for (m in D_MON_Y.findAll(t)) {
            val mon = month(m.groupValues[2]) ?: continue
            ymd(year(m.groupValues[3]), mon, m.groupValues[1].toInt())?.let { found += m.range.first to it }
        }
        for (m in MON_D_Y.findAll(t)) {
            val mon = month(m.groupValues[1]) ?: continue
            ymd(m.groupValues[3].toInt(), mon, m.groupValues[2].toInt())?.let { found += m.range.first to it }
        }
        val pick = found.sortedBy { it.first }.firstOrNull { (_, ms) -> ms >= at - DATE_SLACK_BEFORE_MS && ms <= at + DATE_SLACK_AFTER_MS }
        return day(pick?.second ?: at)
    }

    private fun year(s: String): Int = s.toInt().let { if (it < 100) 2000 + it else it }
    private fun month(name: String): Int? = MONTHS.indexOf(name.lowercase().take(3)).takeIf { it >= 0 }?.plus(1)

    private fun ymd(y: Int, m: Int, d: Int): Long? {
        if (y < 2000 || y > 2100 || m !in 1..12 || d !in 1..31) return null
        val c = Calendar.getInstance()
        c.isLenient = false
        c.clear()
        c.set(y, m - 1, d, 12, 0, 0)     // midday, so the day survives any DST edge in either direction
        return runCatching { c.timeInMillis }.getOrNull()
    }

    fun day(ms: Long): String = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date(ms))
}
