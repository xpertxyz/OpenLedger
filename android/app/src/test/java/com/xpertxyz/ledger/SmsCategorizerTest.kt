package com.xpertxyz.ledger

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SmsCategorizerTest {

    /** The seed list from lib.php's DEFAULT_CATEGORIES, in its order. */
    private val defaults = listOf(
        "Groceries", "Rent", "Utilities", "Dining Out", "Transport", "Health", "Shopping",
        "EMI / Loans", "Subscriptions", "Credit Card Bill", "Entertainment", "Education", "Other",
    )

    private fun pick(merchant: String, kind: String = "upi", cardBill: Boolean = false, cats: List<String> = defaults, learned: Map<String, String> = emptyMap()) =
        SmsCategorizer.suggest(merchant, kind, cardBill, cats, learned)

    @Test fun defaultsCoverTheCommonMerchants() {
        assertEquals("Dining Out", pick("ZOMATO"))
        assertEquals("Dining Out", pick("swiggy@ybl"))
        assertEquals("Groceries", pick("BIGBASKET"))
        assertEquals("Groceries", pick("Blinkit"))
        assertEquals("Transport", pick("UBER INDIA"))
        assertEquals("Transport", pick("HP PETROLEUM"))       // fuel → "Transport" when there is no Fuel category
        assertEquals("Shopping", pick("AMAZON"))
        assertEquals("Subscriptions", pick("AMAZON PRIME"))
        assertEquals("Subscriptions", pick("NETFLIX"))
        assertEquals("Utilities", pick("BESCOM"))
        assertEquals("Utilities", pick("AIRTEL"))
        assertEquals("Groceries", pick("JIOMART"))               // jiomart before jio
        assertEquals("Health", pick("APOLLO PHARMACY"))
        assertEquals("Education", pick("UDEMY"))
        assertEquals("EMI / Loans", pick("BAJAJ FINSERV"))
        assertEquals("Entertainment", pick("BOOKMYSHOW"))
        assertEquals("Other", pick("q1234567@ybl"))
        assertEquals("Other", pick(""))
    }

    @Test fun cardBillGoesToTheCardCategory() {
        assertEquals("Credit Card Bill", pick("", cardBill = true))
        assertEquals("Credit Card Bill", pick("BILLDESK", cardBill = true))
    }

    @Test fun cashComesFromTheAtm() {
        val withCash = defaults + "Cash"
        assertEquals("Cash", pick("SBI ATM", kind = "atm", cats = withCash))
        assertEquals("Other", pick("SBI ATM", kind = "atm"))
    }

    @Test fun learnedBeatsEverything() {
        val learned = mapOf(SmsCategorizer.key("q1234567@ybl") to "Rent", SmsCategorizer.key("ZOMATO") to "Entertainment")
        assertEquals("Rent", pick("q1234567@ybl", learned = learned))
        assertEquals("Entertainment", pick("Zomato", learned = learned))
        // …unless the household has since deleted that category.
        assertEquals("Dining Out", pick("Zomato", cats = defaults - "Entertainment", learned = learned))
    }

    @Test fun aCategoryNamedAfterTheMerchantWins() {
        val cats = defaults + "Swiggy" + "Fuel"
        assertEquals("Swiggy", pick("SWIGGY", cats = cats))
        assertEquals("Fuel", pick("HP PETROLEUM", cats = cats))
    }

    @Test fun renamedCategoriesStillMatchBySynonym() {
        val mine = listOf("Eating out", "Kirana", "Bills & recharge", "Commute", "Doctor", "Clothes", "Misc")
        assertEquals("Eating out", pick("ZOMATO", cats = mine))
        assertEquals("Kirana", pick("BIGBASKET", cats = mine))
        assertEquals("Bills & recharge", pick("BESCOM", cats = mine))
        assertEquals("Commute", pick("UBER", cats = mine))
        assertEquals("Doctor", pick("APOLLO PHARMACY", cats = mine))
        assertEquals("Clothes", pick("MYNTRA", cats = mine))
        assertEquals("Misc", pick("q1234567@ybl", cats = mine))
    }

    @Test fun nothingFitsNothing() {
        assertNull(pick("ZOMATO", cats = emptyList()))
        assertNull(pick("q1234567@ybl", cats = listOf("Rent")))   // no catch-all → the page leaves it unpicked
    }

    @Test fun keysAgreeAcrossSpellings() {
        assertEquals(SmsCategorizer.key("SWIGGY"), SmsCategorizer.key("swiggy "))
        assertEquals("swiggy ltd", SmsCategorizer.key("Swiggy Ltd."))
        assertEquals("q1234567@ybl", SmsCategorizer.key("q1234567@ybl"))
        assertEquals("amazon pay india", SmsCategorizer.key("AMAZON PAY INDIA PVT LTD"))
    }
}
