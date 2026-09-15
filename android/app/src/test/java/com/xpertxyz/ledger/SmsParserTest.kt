package com.xpertxyz.ledger

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.BeforeClass
import org.junit.Test
import java.util.Calendar
import java.util.TimeZone

/**
 * The corpus. One message per bank template the parser has to read, and one per thing it must
 * refuse. When a phone shows a message this gets wrong, the message goes here first and the
 * regex second — the list is the spec.
 */
class SmsParserTest {

    companion object {
        /** Every SMS below "arrived" on the evening of 12 Sep 2026, IST. */
        val AT: Long by lazy {
            Calendar.getInstance().apply { clear(); set(2026, Calendar.SEPTEMBER, 12, 20, 0, 0) }.timeInMillis
        }

        @BeforeClass @JvmStatic
        fun tz() { TimeZone.setDefault(TimeZone.getTimeZone("Asia/Kolkata")) }
    }

    private fun txn(sender: String, body: String): SmsTxn {
        val t = SmsParser.parse(sender, body, AT)
        assertNotNull("should parse: $body", t)
        return t!!
    }

    private fun none(sender: String, body: String) {
        assertNull("should be ignored: $body", SmsParser.parse(sender, body, AT))
    }

    private fun debit(t: SmsTxn, amount: Double, merchant: String, kind: String, date: String = "2026-09-12") {
        assertTrue("expected a debit: $t", t.debit)
        assertEquals(amount, t.amount, 0.001)
        assertEquals(merchant, t.merchant)
        assertEquals(kind, t.kind)
        assertEquals(date, t.date)
    }

    // ── UPI, from the bank's side ─────────────────────────────────────────────────────

    @Test fun hdfcUpiSent() {
        val t = txn("VM-HDFCBK", "Sent Rs.500.00 From HDFC Bank A/C x1234 To SWIGGY On 12/09/26 Ref 123456789012 Not You? Call 18002586161/SMS BLOCK UPI to 7308080808")
        debit(t, 500.0, "SWIGGY", "upi")
        assertEquals("HDFC Bank", t.bank); assertEquals("1234", t.account); assertEquals("123456789012", t.ref)
    }

    @Test fun hdfcUpdateWithInfoLine() {
        val t = txn("AD-HDFCBK-S", "UPDATE: INR 1,250.00 debited from HDFC Bank XX1234 on 12-SEP-26. Info: UPI-123456789012-AMAZON PAY. Avl bal:INR 45,000.00")
        debit(t, 1250.0, "AMAZON PAY", "upi")
        assertEquals("1234", t.account)
    }

    @Test fun hdfcDebitedToVpa() {
        val t = txn("VM-HDFCBK", "Rs.450.00 debited from a/c **1234 on 12-09-26 to VPA zomato@ptybl (UPI Ref No 123456789012). Not you? Call 18002586161")
        debit(t, 450.0, "zomato@ptybl", "upi")
        assertEquals("123456789012", t.ref)
    }

    @Test fun sbiDebitedByWithoutCurrency() {
        val t = txn("JD-SBIUPI", "Dear UPI user A/C X1234 debited by 250.0 on date 12Sep26 trf to ZOMATO Refno 123456789012. If not u? call 1800111109. -SBI")
        debit(t, 250.0, "ZOMATO", "upi")
        assertEquals("SBI", t.bank); assertEquals("1234", t.account)
    }

    @Test fun sbiTransferTo() {
        val t = txn("BP-SBIINB", "Dear SBI User, your A/c X1234-debited by Rs300.0 on 12Sep26 transfer to SWIGGY Ref No 123456789012. If not done by u, fwd this SMS to 7400188888/call 1800111109 to block UPI")
        debit(t, 300.0, "SWIGGY", "upi")
    }

    @Test fun iciciSemicolonCredited() {
        val t = txn("AX-ICICIB", "ICICI Bank Acct XX123 debited for Rs 450.00 on 12-Sep-26; SWIGGY credited. UPI:123456789012. Call 18002662 for dispute. SMS BLOCK 123 to 9215676766.")
        debit(t, 450.0, "SWIGGY", "upi")
        assertEquals("ICICI Bank", t.bank); assertEquals("123", t.account); assertEquals("123456789012", t.ref)
    }

    @Test fun axisUpiP2m() {
        val t = txn("VK-AXISBK", "INR 750.00 debited A/c no. XX1234 12-09-26 18:30:05 UPI/P2M/123456789012/ZOMATO SMS BLOCKUPI Cust ID to 919951860002, if not you - Axis Bank")
        debit(t, 750.0, "ZOMATO", "upi")
        assertEquals("Axis Bank", t.bank)
    }

    @Test fun kotakSentToHandle() {
        val t = txn("CP-KOTAKB", "Sent Rs.120.00 from Kotak Bank AC X1234 to q1234567@ybl on 12-09-26.UPI Ref 123456789012. Not you, kotak.com/fraud")
        debit(t, 120.0, "q1234567@ybl", "upi")
        assertEquals("Kotak", t.bank); assertEquals("1234", t.account)
    }

    @Test fun pnbSlashInfo() {
        val t = txn("JM-PNBSMS", "A/c XX1234 debited INR 600.00 Dt 12Sep26 UPI/12345678/ZOMATO. Bal INR 10,000 -PNB")
        debit(t, 600.0, "ZOMATO", "upi")
        assertEquals("PNB", t.bank)
    }

    @Test fun bobTransferredFrom() {
        val t = txn("VM-BOBTXN", "Rs.300.00 transferred from A/c ...1234 to:UPI/123456789012/swiggy@ybl. Total Bal:Rs.10,000.00CR. Avlbl Amt:Rs.10,000.00(12-09-2026 20:10:00) - Bank of Baroda")
        debit(t, 300.0, "swiggy@ybl", "upi")
        assertEquals("Bank of Baroda", t.bank)
    }

    @Test fun idfcForUpiTo() {
        val t = txn("AD-IDFCFB", "Your A/C XXXXXX1234 has been debited with INR 999.00 on 12-Sep-2026 12:10:00 for UPI to swiggy@axisbank. Avl Bal: INR 5,000.00. -IDFC FIRST Bank")
        debit(t, 999.0, "swiggy@axisbank", "upi")
        assertEquals("IDFC FIRST", t.bank)
    }

    @Test fun yesViaUpiTo() {
        val t = txn("VM-YESBNK", "Rs 240.00 debited from YES BANK a/c XX1234 on 12-SEP-2026 via UPI to zomato@ybl. Ref 123456789012. Avl Bal Rs 8,000")
        debit(t, 240.0, "zomato@ybl", "upi")
    }

    @Test fun indusindTowardsUpiDash() {
        val t = txn("VM-INDUSB", "Your A/c XX1234 is debited for INR 450.00 on 12/09/2026 towards UPI-ZOMATO. Avl Bal INR 12,000")
        debit(t, 450.0, "ZOMATO", "upi")
        assertEquals("IndusInd", t.bank)
    }

    @Test fun federalForUpiTxnTo() {
        val t = txn("AD-FEDBNK", "Rs 300.00 debited from your A/c XX1234 for UPI txn to swiggy@ybl on 12-09-2026. Bal: Rs 5,000. -Federal Bank")
        debit(t, 300.0, "swiggy@ybl", "upi")
    }

    @Test fun upiAutopayMandateIsARealDebit() {
        val t = txn("VM-HDFCBK", "Rs.649.00 has been debited from your account XX1234 for NETFLIX via UPI AutoPay on 12-09-26. UPI Ref No 123456789012")
        debit(t, 649.0, "NETFLIX", "upi")
        assertEquals("123456789012", t.ref)
    }

    // ── Cards ─────────────────────────────────────────────────────────────────────

    @Test fun hdfcDebitCardSpentAt() {
        val t = txn("VM-HDFCBK", "Rs 2500.00 spent on HDFC Bank Card x1234 at AMAZON on 2026-09-12:14:22:10. Avl bal Rs 1,00,000. Not you? Call 18002586161")
        debit(t, 2500.0, "AMAZON", "card")
        assertEquals("1234", t.account); assertFalse(t.cardBill)
    }

    @Test fun hdfcCreditCardYouveSpent() {
        val t = txn("VM-HDFCBK", "Alert: You've spent Rs.1,200.00 on HDFC Bank Credit Card xx1234 at ZOMATO on 12-09-2026 14:22:10. Avl Limit: Rs 98,800.00")
        debit(t, 1200.0, "ZOMATO", "card")
        assertFalse("a spend on the card is not a card bill", t.cardBill)
    }

    @Test fun hdfcThankYouForUsing() {
        val t = txn("VM-HDFCBK", "Thank you for using HDFC Bank Card XX1234 for Rs 850.00 at DOMINOS on 12-09-2026 20:01:11. Avl bal Rs 1,00,000")
        debit(t, 850.0, "DOMINOS", "card")
    }

    @Test fun iciciSpentUsingCardOnMerchant() {
        val t = txn("AX-ICICIB", "INR 3,200.00 spent using ICICI Bank Card XX1234 on 12-Sep-26 on AMAZON. Avl Limit: INR 96,800.00. If not you, call 1800 2662.")
        debit(t, 3200.0, "AMAZON", "card")
    }

    @Test fun iciciCardUsedForTransactionMonDdYyyy() {
        val t = txn("AX-ICICIB", "Your ICICI Bank Credit Card XX1234 has been used for a transaction of INR 999.00 on Sep 12, 2026 at 10:15:00 at NETFLIX. Avl Limit INR 50,000")
        debit(t, 999.0, "NETFLIX", "card")
    }

    @Test fun axisSpentCardNameAfterTime() {
        val t = txn("VK-AXISBK", "Spent Card no. XX1234 INR 2,499.00 12-09-26 14:10:00 FLIPKART Avl Lmt INR 1,47,501.00 SMS BLOCK 1234 to 919951860002, if not you - Axis Bank")
        debit(t, 2499.0, "FLIPKART", "card")
        assertEquals("1234", t.account)
    }

    @Test fun sbiCardSpentOnYourCard() {
        val t = txn("VM-SBICRD", "Rs.1,299.00 spent on your SBI Credit Card ending 1234 at AMAZON on 12/09/26. Trxn. not done by you? Report at https://sbicard.com/Dispute")
        debit(t, 1299.0, "AMAZON", "card")
        assertEquals("SBI Card", t.bank)
    }

    @Test fun amexFullMonthName() {
        val t = txn("VM-AMEXIN", "Thank you for using your Card ending 1234 for INR 3,000.00 at TATA CLIQ on 12 September 2026.")
        debit(t, 3000.0, "TATA CLIQ", "card")
        assertEquals("Amex", t.bank)
    }

    @Test fun kotakCardDebitedAt() {
        val t = txn("CP-KOTAKB", "Rs.1500.00 is debited from Kotak Bank Card XX1234 at UBER on 12-09-2026 08:15:00. Not you? Call 18602662666")
        debit(t, 1500.0, "UBER", "card")
    }

    @Test fun cardBillPaidFromAccountIsFlagged() {
        val t = txn("VM-HDFCBK", "Rs.15,000.00 debited from a/c XX1234 on 12-09-26 to HDFC Bank Credit Card XX5678 (UPI Ref No 123456789012)")
        assertTrue(t.debit); assertEquals(15000.0, t.amount, 0.001)
        assertTrue("paying the card bill from the account is flagged", t.cardBill)
        assertEquals("", t.merchant)      // the card is not a merchant
    }

    @Test fun cardBillViaBillDeskIsFlagged() {
        val t = txn("BP-SBIINB", "Your A/c X1234 is debited for Rs.12,000.00 on 12-09-26 towards Credit Card bill payment via BillDesk. Avl Bal Rs 30,000")
        assertTrue(t.cardBill)
    }

    // ── Cash and transfers ───────────────────────────────────────────────────────────

    @Test fun sbiAtmWithdrawal() {
        val t = txn("BP-SBIINB", "Rs.2,000 withdrawn at SBI ATM from A/c X1234 on 12Sep26 Transaction Number 1234. Avl Bal Rs 18,000")
        debit(t, 2000.0, "SBI ATM", "atm")
        assertEquals("", t.ref)     // four digits is not a reference
    }

    @Test fun impsOut() {
        val t = txn("VM-HDFCBK", "Rs.5,000.00 debited from a/c XX1234 on 12-09-26 to RAHUL KUMAR via IMPS. Ref no 123456789012. Avl bal Rs 20,000")
        debit(t, 5000.0, "RAHUL KUMAR", "transfer")
    }

    // ── Credits: found, but never listed ──────────────────────────────────────────────

    @Test fun creditsAreCreditsNotDebits() {
        val credits = listOf(
            "VM-HDFCBK" to "Money Received - Rs 5,000.00 credited to your HDFC Bank a/c XX1234 on 12-09-26 by a/c linked to VPA rahul@okicici (UPI Ref No. 123456789012).",
            "BP-SBIINB" to "Your a/c no. XX1234 is credited by Rs.50,000.00 on 12/09/26 by a/c linked to mobile 9XXXXXX123 (IMPS Ref no 123456789012)",
            "CP-KOTAKB" to "Received Rs.500.00 in your Kotak Bank AC X1234 from rahul@okaxis on 12-09-26.UPI Ref:123456789012.",
            "VK-AXISBK" to "INR 25,000.00 credited to A/c no. XX1234 on 12-09-26 at 10:00:00 IST. Info- NEFT/XXXX/EMPLOYER. Avl Bal- INR 55,000.00 - Axis Bank",
            "VM-HDFCBK" to "Payment of Rs 15,000.00 received towards your HDFC Bank Credit Card ending 5678 on 12-09-26.",
            "AX-ICICIB" to "Dear Customer, Acct XX123 is credited with Rs 10,000.00 on 12-Sep-26 from XYZ. IMPS Ref. no. 123456789012 - ICICI Bank",
            "VM-HDFCBK" to "Reversal of Rs 500.00 debited on 10-09-26 has been credited to your a/c XX1234 on 12-09-26. Ref 123456789012",
            "AX-ICICIB" to "Refund of INR 1,299.00 for your AMAZON order has been credited to ICICI Bank Card XX1234 on 12-Sep-26.",
        )
        for ((s, b) in credits) {
            val t = SmsParser.parse(s, b, AT)
            if (t != null) assertFalse("must not be a debit: $b", t.debit)
        }
    }

    // ── Not transactions at all ───────────────────────────────────────────────────────

    @Test fun otpsAreIgnoredEvenWithAnAmount() {
        none("VM-HDFCBK", "123456 is the OTP for txn of INR 2,499.00 at FLIPKART on your HDFC Bank Credit Card XX1234. Valid till 10:20. Do not share OTP.")
        none("AX-ICICIB", "Your OTP for transaction of Rs.500 on ICICI Bank Card XX1234 at AMAZON is 123456. Do not share it with anyone.")
        none("VM-SBICRD", "Use OTP 123456 to pay Rs 1,200.00 to ZOMATO from your SBI Card ending 1234. Do not share.")
    }

    @Test fun dueBillsAndFutureDebitsAreIgnored() {
        none("VM-HDFCBK", "Rs 2,499.00 is due on your HDFC Bank Credit Card XX1234 by 20-09-26. Min due Rs 200.00. Pay via NetBanking.")
        none("VM-HDFCBK", "Autopay: Rs 649.00 will be debited from your a/c XX1234 for NETFLIX on 15-09-26. Ensure sufficient balance.")
        none("BP-SBIINB", "Your EMI of Rs 5,000.00 for loan a/c XX1234 is due on 05-10-26. Please maintain balance.")
        none("VM-HDFCBK", "Reminder: Your credit card statement for Rs 12,345.00 is ready. Total due Rs 12,345.00 by 25-09-26.")
    }

    @Test fun requestsFailuresAndBalancesAreIgnored() {
        none("VM-HDFCBK", "RAHUL has requested Rs 500.00 from you via UPI. Approve in your app by 12-09-26 21:00. UPI Ref 123456789012")
        none("AX-ICICIB", "Txn of Rs 500.00 at AMAZON on ICICI Bank Card XX1234 on 12-Sep-26 failed due to insufficient funds.")
        none("VK-AXISBK", "INR 2,499.00 transaction on Card XX1234 at FLIPKART was declined on 12-09-26. Call 18604195555 - Axis Bank")
        none("BP-SBIINB", "Dear Customer, your account XX1234 balance is Rs 12,345.67 as on 12-09-26. -SBI")
        none("VM-HDFCBK", "Low balance alert: Avl bal in a/c XX1234 is Rs 500.00. Add funds to avoid charges.")
    }

    @Test fun promotionsAreIgnored() {
        none("VM-HDFCBK", "Get 10% cashback up to Rs 100 on your first Swiggy order with HDFC Bank Card. T&C apply. Offer valid till 30-09-26.")
        none("AD-ZOMATO", "Flat Rs 150 OFF on orders above Rs 499. Use code TREAT. Hurry, limited period offer!")
        none("VM-HDFCBK", "Spend Rs 5,000 on your HDFC Bank Card this month and win a voucher worth Rs 500. T&C apply.")
        none("AD-HDFCBK-P", "Rs 500 debited from a/c XX1234 to VPA x@ybl on 12-09-26")   // promotional header, whatever it says
    }

    @Test fun peopleAndShopsAreIgnored() {
        none("+919876543210", "Bhai paid Rs 500 to the plumber from my a/c, send it back via UPI")
        none("9876543210", "Rs 500 debited from a/c for the trip, please pay")
        none("VM-SWIGGY", "Your order of Rs 449.00 has been placed! Paid via UPI. Track it in the app.")
        none("AD-IRCTC", "Booking confirmed. Rs 1,200.00 paid for PNR 1234567890, Bangalore to Chennai on 20-09-26.")
    }

    // ── The pieces ───────────────────────────────────────────────────────────────────

    @Test fun amountSkipsBalancesAndLimits() {
        assertEquals(500.0, SmsParser.amountOf("Rs.500.00 debited from A/c. Avl bal Rs.12,345.00")!!, 0.001)
        assertEquals(1200.0, SmsParser.amountOf("Avl Limit: Rs 98,800.00 after spending Rs 1,200.00")!!, 0.001)
        assertEquals(123456.0, SmsParser.amountOf("INR 1,23,456.00 debited")!!, 0.001)
        assertEquals(250.0, SmsParser.amountOf("A/C X1234 debited by 250.0 on date 12Sep26")!!, 0.001)
        assertEquals(500.0, SmsParser.amountOf("Amt: 500.00 INR debited")!!, 0.001)
        assertNull(SmsParser.amountOf("Your OTP is 123456 within 24 hours"))
        assertNull(SmsParser.amountOf("debited 12-09-26 with no amount"))
    }

    @Test fun directionRules() {
        assertEquals(true, SmsParser.directionOf("Rs 500 debited from a/c and credited to VPA x@ybl"))
        assertEquals(false, SmsParser.directionOf("Payment of Rs 500 received towards your card"))
        assertEquals(true, SmsParser.directionOf("You paid Rs 500 to ZOMATO"))
        assertEquals(false, SmsParser.directionOf("Reversal of Rs 500 debited on 10-09 has been credited"))
        assertEquals(false, SmsParser.directionOf("Rs 500 credited to your a/c"))
        assertNull(SmsParser.directionOf("Your a/c balance is Rs 500"))
    }

    @Test fun datesInTheText() {
        assertEquals("2026-09-11", SmsParser.dateOf("spent on 11-09-26 at X", AT))
        assertEquals("2026-09-11", SmsParser.dateOf("on 11Sep26 trf", AT))
        assertEquals("2026-09-11", SmsParser.dateOf("on 11-Sep-2026 12:10:00", AT))
        assertEquals("2026-09-11", SmsParser.dateOf("on 11 September 2026.", AT))
        assertEquals("2026-09-11", SmsParser.dateOf("on Sep 11, 2026 at 10:15", AT))
        assertEquals("2026-09-11", SmsParser.dateOf("on 2026-09-11:14:22:10.", AT))
        // A reference number that happens to look like a date, months away: not taken.
        assertEquals("2026-09-12", SmsParser.dateOf("Ref 12-01-25 for the txn", AT))
        // No date at all: the day the SMS arrived.
        assertEquals("2026-09-12", SmsParser.dateOf("debited, no date here", AT))
        // A date after the SMS is a typo or a due date, not when the money moved.
        assertEquals("2026-09-12", SmsParser.dateOf("by 20-09-26", AT))
    }

    @Test fun merchantNamesComeOutClean() {
        assertEquals("ZOMATO", SmsParser.merchantOf("UPI/P2M/123456789012/ZOMATO SMS BLOCKUPI Cust ID to 919951860002"))
        assertEquals("AMAZON PAY", SmsParser.merchantOf("Info: UPI-123456789012-AMAZON PAY. Avl bal:INR 45,000.00"))
        assertEquals("Amazon.in", SmsParser.merchantOf("spent on card at Amazon.in on 12-09-26"))
        assertEquals("rahul.k@okicici", SmsParser.merchantOf("to VPA rahul.k@okicici (UPI Ref No 1234)"))
        assertEquals("", SmsParser.merchantOf("Rs 500 debited from a/c XX1234 on 12-09-26. Avl bal Rs 100"))
        assertEquals("", SmsParser.merchantOf("Not You? Call 18002586161/SMS BLOCK UPI to 7308080808"))
    }
}
