package com.xpertxyz.ledger

/**
 * Which of the household's own categories a parsed SMS most likely belongs to.
 *
 * Nothing here is a model. Three lookups, in order of how much they know about this household:
 *
 *   1. what the household said last time about this merchant (the learned map, filled in by
 *      every Add on the review page — correct "q1234567@ybl" once and it stays corrected)
 *   2. a category whose own name appears in the merchant ("Swiggy", "Netflix", "Uber")
 *   3. a merchant-keyword table that names a kind of spend, mapped onto the household's
 *      categories by synonyms of their names — so a category called "Eating out" still gets
 *      Zomato, and one called "Utilities" still gets BESCOM
 *
 * Failing all three, "Other" (or whatever the household calls its catch-all). Pure Kotlin, so
 * it is tested on the JVM beside the parser.
 */
object SmsCategorizer {

    private val IC = RegexOption.IGNORE_CASE

    /**
     * Merchant words → a kind of spend. Ordered: specific brands before generic words, so
     * "amazon prime" is a subscription before "amazon" is shopping and "jiomart" is groceries
     * before "jio" is a phone bill. First match wins.
     */
    private val MERCHANTS: List<Pair<String, Regex>> = listOf(
        "subscriptions" to Regex("""netflix|spotify|youtube|prime video|amazon prime|apple\.com|apple ?(?:services|media)|itunes|google ?(?:play|one|storage)|icloud|microsoft|office ?365|adobe|canva|chatgpt|openai|claude|anthropic|notion|dropbox|linkedin|kindle|audible|jiosaavn|saavn|wynk|gaana|hotstar|disney|zee5|sony ?liv|jio ?cinema|membership|subscription""", IC),
        "groceries" to Regex("""bigbasket|big ?basket|blinkit|zepto|instamart|dmart|d-?mart|reliance (?:fresh|smart)|more (?:retail|supermarket)|jio ?mart|grofers|nature'?s basket|dunzo|spencer|supermarket|super ?market|kirana|provision|\bmart\b|vegetable|fruit|dairy|milk|grocer|ratnadeep|vijetha|star bazaar|lulu|hypermarket""", IC),
        "food" to Regex("""swiggy|zomato|domino|mcdonald|kfc|pizza|burger|starbucks|subway|dunkin|eatsure|box8|faasos|behrouz|biryani|bakery|chaayos|chai ?point|restaurant|dhaba|kitchen|barbeque|haldiram|wow ?momo|cafe|coffee|third wave|blue tokai|dining|hotel|eatery|foods?\b|snacks?\b|sweets|tiffin|mess\b|canteen|dosa|idli|bar\b|pub\b|brewery""", IC),
        "fuel" to Regex("""petrol|petroleum|hpcl|hp ?petro|bpcl|bharat ?petro|iocl|indian ?oil|indianoil|\bshell\b|nayara|essar|\bfuel|filling station|\bpump\b|\bcng\b|jio-?bp|service station""", IC),
        "transport" to Regex("""\buber|\bola\b|rapido|\bmetro\b|irctc|redbus|red ?bus|makemytrip|goibibo|indigo|air ?india|vistara|spicejet|akasa|fastag|parking|\btoll\b|yatra|cleartrip|ixigo|bmtc|dmrc|ksrtc|msrtc|tsrtc|apsrtc|namma ?yatri|blu ?smart|railway|\brail\b|airline|airport|\bcab\b|taxi|\bauto\b|\bbus\b|travels?\b""", IC),
        "entertainment" to Regex("""bookmyshow|book ?my ?show|\bpvr\b|inox|cinepolis|cinema|movie|multiplex|playstation|\bsteam\b|xbox|epic games|gaming|\bgames?\b|club\b|concert|amusement|wonderla|imagica""", IC),
        "health" to Regex("""apollo|pharmacy|pharmeasy|1mg|netmeds|medplus|med ?plus|hospital|clinic|diagnostic|\blabs?\b|practo|dental|dentist|doctor|\bdr\.?\s|medical|medico|chemist|cult\.?fit|cultfit|\bgym\b|fitness|healthkart|wellness|optical|opticians?|\beye\b|physio""", IC),
        "education" to Regex("""school|college|university|\bfees?\b|udemy|coursera|byju|unacademy|vedantu|tuition|academy|physics ?wallah|classes|institute|training|\bbooks?\b|stationery|library""", IC),
        "insurance" to Regex("""insurance|\blic\b|policy|premium|sbi life|icici pru|hdfc life|hdfc ergo|star health|max life|tata aig|\backo\b|\bdigit\b|bajaj allianz|niva bupa|care health|new india assurance|assurance""", IC),
        "investment" to Regex("""zerodha|groww|upstox|kuvera|\bcoin\b|mutual fund|\bsip\b|\bnps\b|\bppf\b|etmoney|et money|paytm money|angel ?one|smallcase|indmoney|ind money|5paisa|icici ?direct|hdfc sec|kotak sec|\bmf\b|\bamc\b|nippon|axis mf|sbi mf|mirae|parag parikh|ppfas|quant mf|\bbse\b|\bnse\b|clearing corp|indian clearing|\bcams\b|kfin|karvy|\bfd\b|fixed deposit|\brd\b""", IC),
        "emi" to Regex("""\bemi\b|\bloan|bajaj finserv|bajaj fin|hdfc ltd|finance ltd|fincorp|capital ltd|\bnbfc\b|repayment|instal?lment|lending""", IC),
        "rent" to Regex("""\brent|society|maintenance|nobroker|no broker|housing|apartment|landlord|\bflat\b|pg\b|hostel""", IC),
        "personal" to Regex("""salon|\bspa\b|barber|urban ?company|urbanclap|parlou?r|beauty|grooming|laundry|dry ?clean|tailor|cosmetic""", IC),
        "pets" to Regex("""\bpets?\b|petsmart|\bvet\b|veterinary|heads up for tails|supertails""", IC),
        "kids" to Regex("""\btoys?\b|hamleys|firstcry|first ?cry|\bkids?\b|daycare|creche|preschool|play ?school""", IC),
        "gifts" to Regex("""\bgifts?\b|donation|donate|charity|temple|\btrust\b|\bngo\b|foundation|relief fund|church|mosque""", IC),
        "shopping" to Regex("""amazon|flipkart|myntra|ajio|meesho|nykaa|tata ?cliq|croma|reliance digital|decathlon|ikea|lifestyle|pantaloons|westside|zara|h&m|uniqlo|snapdeal|shopsy|lenskart|zudio|max fashion|trends|vijay sales|\bboat\b|apple store|samsung|shopping|\bstores?\b|\bmall\b|bazaar|emporium|textiles?|jewel|titan|tanishq""", IC),
        "utilities" to Regex("""electric|bescom|tneb|tangedco|msedcl|mseb|bses|tata power|adani electric|torrent power|cesc|kseb|apspdcl|tsspdcl|uppcl|pspcl|water|\bgas\b|indane|hp gas|bharat gas|mahanagar gas|\bigl\b|broadband|airtel|\bjio\b|\bvi\b|vodafone|bsnl|act fibernet|hathway|tata ?play|dish ?tv|d2h|sun direct|\bdth\b|postpaid|recharge|bill ?desk|euronet|bill payment|\bbbps\b|bill\b""", IC),
    )

    /**
     * How a kind of spend shows up in a category's name, as word-start regex fragments.
     * Ordered by preference within each kind, and the first synonym that names a category
     * wins — so "food" prefers a category called "Dining Out" over one called "Household".
     */
    private val SYNONYMS: Map<String, List<String>> = mapOf(
        "subscriptions" to listOf("subscri", "ott\\b", "stream", "membership", "digital", "apps?\\b", "entertain", "internet"),
        "groceries" to listOf("grocer", "kirana", "supermarket", "vegetable", "provision", "essential", "household", "market", "home"),
        "food" to listOf("dining", "food", "restaurant", "eat", "meal", "snack", "takeaway", "delivery", "cafe", "zomato", "swiggy"),
        "fuel" to listOf("fuel", "petrol", "diesel", "vehicle", "cars?\\b", "bike", "transport", "travel", "commute"),
        "transport" to listOf("transport", "travel", "commute", "cabs?\\b", "taxi", "auto", "bus(?:es)?\\b", "trains?\\b", "flight", "vehicle", "cars?\\b", "trips?\\b"),
        "entertainment" to listOf("entertain", "movie", "cinema", "fun\\b", "leisure", "outing", "games?\\b", "subscri"),
        "health" to listOf("health", "medic", "pharma", "doctor", "hospital", "fitness", "gym", "wellness", "care\\b"),
        "education" to listOf("educat", "school", "college", "tuition", "course", "learn", "books?\\b", "fees", "kids?\\b", "child"),
        "insurance" to listOf("insur", "policy", "premium", "protection", "health", "life\\b", "emi\\b", "loan"),
        "investment" to listOf("invest", "sip\\b", "mutual", "stock", "fund", "saving", "deposit", "wealth"),
        "emi" to listOf("emi\\b", "loan", "repay", "finance", "debt", "instal"),
        "rent" to listOf("rent", "house", "home", "housing", "society", "maintenance", "accommodation"),
        "personal" to listOf("personal", "salon", "beauty", "groom", "self", "care\\b", "shopping"),
        "pets" to listOf("pets?\\b", "vet\\b", "animal", "dogs?\\b", "cats?\\b"),
        "kids" to listOf("kids?\\b", "child", "baby", "toys?\\b", "school", "education", "family"),
        "gifts" to listOf("gift", "donat", "charity", "celebrat", "festival", "religio"),
        "shopping" to listOf("shopping", "shop", "clothes", "clothing", "apparel", "fashion", "amazon", "flipkart", "online", "personal"),
        "utilities" to listOf("utilit", "bill", "electric", "power", "water", "gas\\b", "internet", "broadband", "mobile", "phone", "recharge", "household", "home"),
        "cardbill" to listOf("credit card", "card bill", "card", "cc\\b"),
        "cash" to listOf("cash", "atm", "withdraw"),
        "other" to listOf("other", "misc", "general", "uncategori"),
    )

    /**
     * The learned map's key for a merchant: enough to recognise the same counterparty again,
     * little enough that "SWIGGY" and "swiggy " and "Swiggy Ltd" agree. Digits stay, because
     * in a VPA like q1234567@ybl they are the identity.
     */
    fun key(merchant: String): String =
        merchant.lowercase().replace(Regex("""[^a-z0-9@ ]"""), " ").trim()
            .split(Regex("""\s+""")).filter { it.isNotEmpty() }.take(3).joinToString(" ")

    /**
     * @param categories the household's category names, in its own order
     * @param learned    merchant key → category name, from earlier reviews
     * @return one of [categories], or null when the household has none that fits at all
     */
    fun suggest(
        merchant: String,
        kind: String,
        cardBill: Boolean,
        categories: List<String>,
        learned: Map<String, String>,
    ): String? {
        if (categories.isEmpty()) return null
        learned[key(merchant)]?.let { name -> categories.firstOrNull { it.equals(name, true) }?.let { return it } }
        if (cardBill) byName(categories, SYNONYMS.getValue("cardbill"))?.let { return it }
        if (merchant.isNotBlank()) {
            for (c in categories) {
                if (c.length >= 3 && Regex("""\b${Regex.escape(c)}\b""", IC).containsMatchIn(merchant)) return c
            }
        }
        if (kind == "atm") byName(categories, SYNONYMS.getValue("cash"))?.let { return it }
        for ((bucket, rx) in MERCHANTS) {
            if (rx.containsMatchIn(merchant)) byName(categories, SYNONYMS.getValue(bucket))?.let { return it }
        }
        return byName(categories, SYNONYMS.getValue("other"))
    }

    /**
     * The first category, by synonym preference, whose name starts a word with the synonym.
     * Anchored at a word start so that "car" finds "Car" and "Cars" but never "Credit Card".
     */
    private fun byName(categories: List<String>, synonyms: List<String>): String? {
        for (syn in synonyms) {
            val rx = Regex("""\b(?:$syn)""", IC)
            categories.firstOrNull { rx.containsMatchIn(it) }?.let { return it }
        }
        return null
    }
}
