package com.xpertxyz.ledger

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.provider.Telephony
import android.webkit.JavascriptInterface
import androidx.core.content.ContextCompat
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/**
 * Expenses read out of the phone's bank SMS, offered to the page as a list to tick.
 *
 * The inbox is read here, natively, and only here. What the page gets is the parsed row —
 * amount, merchant, date, a suggested category — plus enough of the text to check it against.
 * Nothing about an SMS ever leaves the phone by itself: the rows the household ticks are
 * posted to the ledger it is looking at, through the same `createExpense()` as the Add tab,
 * and that is the only way out.
 *
 * Read once. A cursor holds the arrival time of the newest SMS processed, and every scan
 * reads `date > cursor`. Rows wait in a file until they are added or skipped, so closing the
 * app mid-review loses nothing and re-reads nothing. The first scan looks back a week; after
 * that, only forward.
 *
 * Like every JavascriptInterface in this app, this is handed to whatever page the WebView
 * shows, and in online mode that includes Google's sign-in. Every method that hands over SMS
 * content or changes state asks [MainActivity.onOurPage] first; only [status] answers anyone.
 */
class SmsBridge(private val activity: MainActivity) {

    companion object {
        private const val PREFS = "sms"
        private const val ENABLED = "enabled"
        private const val CURSOR = "cursor"          // epoch ms of the newest SMS read
        private const val LAST_SCAN = "last_scan"
        private const val CREDITS = "credits"        // seen and left alone, for the panel to say so
        private const val LEARNED = "learned"        // JSON object: merchant key → category name
        private const val FIRST_RUN_DAYS = 7L
        /** A file, not a database: a household gets a few rows a day, and 300 is weeks of neglect. */
        private const val MAX_PENDING = 300
        private const val MAX_LEARNED = 1000
        /** Enough of the SMS to recognise it on the review page. */
        private const val TEXT_MAX = 220
    }

    private fun prefs() = activity.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    private val file: File get() = File(activity.filesDir, "sms-pending.json")

    fun enabled(): Boolean = prefs().getBoolean(ENABLED, false)
    fun granted(): Boolean =
        ContextCompat.checkSelfPermission(activity, Manifest.permission.READ_SMS) == PackageManager.PERMISSION_GRANTED
    private fun allowed(): Boolean = activity.onOurPage()

    /** What the drawer panel and the pill need. Safe to answer any page: it holds no SMS. */
    @JavascriptInterface
    fun status(): String = JSONObject()
        .put("enabled", enabled())
        .put("granted", granted())
        .put("pending", load().length())
        .put("lastScan", prefs().getLong(LAST_SCAN, 0L))
        .put("credits", prefs().getInt(CREDITS, 0))
        .put("since", prefs().getLong(CURSOR, 0L))
        .toString()

    /** Asks Android for READ_SMS. The answer comes back through [onPermission]; the page is reloaded after. */
    @JavascriptInterface
    fun enable() {
        if (!allowed()) return
        activity.runOnUiThread { activity.requestSmsAccess() }
    }

    /**
     * Stop reading. The cursor stays, so off-and-on again does not re-offer a week that was
     * already dealt with; [onPermission] clamps it if it has gone stale. The learned categories
     * stay too: they are the household's own corrections and cost nothing to keep.
     */
    @JavascriptInterface
    fun disable() {
        if (!allowed()) return
        prefs().edit().putBoolean(ENABLED, false).remove(CREDITS).apply()
        synchronized(this) { file.delete() }
    }

    /** Read the inbox now. Returns how many new debits were found. */
    @JavascriptInterface
    fun scan(): Int = if (allowed()) scanIfEnabled() else 0

    /**
     * The rows waiting for review, newest first, each with a suggested category resolved
     * against the list the page passes in: `[{"id":1,"name":"Groceries"}, …]`.
     */
    @JavascriptInterface
    fun pending(categoriesJson: String): String {
        if (!allowed()) return "[]"
        val cats = runCatching { JSONArray(categoriesJson) }.getOrElse { JSONArray() }
        val names = ArrayList<String>()
        val idByName = HashMap<String, Int>()
        for (i in 0 until cats.length()) {
            val c = cats.optJSONObject(i) ?: continue
            val n = c.optString("name")
            if (n.isEmpty()) continue
            names += n
            idByName[n] = c.optInt("id")
        }
        val learned = learned()
        // By the day the money moved, then by arrival — the page draws a heading per day, and a
        // bank that alerts a day late would otherwise put "Today" on screen twice.
        val rows = load().let { a -> (0 until a.length()).map { a.getJSONObject(it) } }
            .sortedWith(compareByDescending<JSONObject> { it.optString("date") }.thenByDescending { it.optLong("at") })
        val out = JSONArray()
        for (r in rows) {
            val name = SmsCategorizer.suggest(
                r.optString("merchant"), r.optString("kind"), r.optBoolean("cardBill"), names, learned,
            )
            out.put(
                JSONObject(r.toString())
                    .put("category", name ?: "")
                    .put("category_id", name?.let { idByName[it] } ?: 0),
            )
        }
        return out.toString()
    }

    /**
     * The page reporting what it did with the rows: `added` is `[{"id","merchant","category"}]`
     * — the category as finally chosen, which is what gets learned — and `skipped` is `[id, …]`.
     * Both are dropped from the waiting list and never offered again.
     */
    @JavascriptInterface
    fun done(addedJson: String, skippedJson: String) {
        if (!allowed()) return
        val added = runCatching { JSONArray(addedJson) }.getOrElse { JSONArray() }
        val skipped = runCatching { JSONArray(skippedJson) }.getOrElse { JSONArray() }
        val drop = HashSet<Long>()
        val learned = learned()
        for (i in 0 until added.length()) {
            val a = added.optJSONObject(i) ?: continue
            drop += a.optLong("id")
            val m = SmsCategorizer.key(a.optString("merchant"))
            val c = a.optString("category")
            if (m.isNotBlank() && c.isNotBlank()) learned[m] = c
        }
        for (i in 0 until skipped.length()) drop += skipped.optLong(i)
        synchronized(this) {
            val list = load()
            val keep = JSONArray()
            for (i in 0 until list.length()) {
                val r = list.getJSONObject(i)
                if (r.optLong("id") !in drop) keep.put(r)
            }
            save(keep)
        }
        saveLearned(learned)
        log("sms: ${added.length()} added, ${skipped.length()} skipped, ${learned.size} merchants learned")
    }

    /**
     * The permission dialog's answer. Enabling is the grant; a refusal leaves it off.
     *
     * A cursor older than the first-run window is pulled forward to it: switched off for months
     * and on again should read the last week, not replay the gap. A phone merely unopened for
     * ten days is a different case and is not touched here — it reads all ten.
     */
    fun onPermission(granted: Boolean) {
        val floor = System.currentTimeMillis() - FIRST_RUN_DAYS * 86_400_000L
        val cursor = prefs().getLong(CURSOR, 0L)
        val e = prefs().edit().putBoolean(ENABLED, granted)
        if (granted && cursor in 1 until floor) e.putLong(CURSOR, floor)
        e.apply()
        if (!granted) log("sms: READ_SMS refused")
    }

    /** What MainActivity runs on every resume. Cheap when nothing arrived: one indexed query. */
    fun scanIfEnabled(): Int = if (enabled() && granted()) scanNow() else 0

    /**
     * Read everything newer than the cursor, keep the debits, advance the cursor.
     *
     * A bank + wallet pair for one payment carries the same UPI reference, so a ref already
     * waiting with the same amount is the same money and is dropped. Nothing else is
     * deduplicated: two identical chais ten minutes apart are two chais.
     */
    @Synchronized
    private fun scanNow(): Int {
        val now = System.currentTimeMillis()
        val prev = prefs().getLong(CURSOR, 0L)
        val since = if (prev == 0L) now - FIRST_RUN_DAYS * 86_400_000L else prev
        val pending = load()
        val ids = HashSet<Long>()
        val seen = HashSet<String>()
        for (i in 0 until pending.length()) {
            val r = pending.getJSONObject(i)
            ids += r.optLong("id")
            r.optString("ref").takeIf { it.isNotEmpty() }?.let { seen += it + "|" + r.optDouble("amount") }
        }
        var newest = prev
        var added = 0
        var credits = 0
        try {
            activity.contentResolver.query(
                Telephony.Sms.Inbox.CONTENT_URI,
                arrayOf(Telephony.Sms._ID, Telephony.Sms.ADDRESS, Telephony.Sms.DATE, Telephony.Sms.BODY),
                "${Telephony.Sms.DATE} > ?", arrayOf(since.toString()),
                "${Telephony.Sms.DATE} ASC",
            )?.use { c ->
                while (c.moveToNext()) {
                    val id = c.getLong(0)
                    val at = c.getLong(2)
                    if (at > newest) newest = at
                    val body = c.getString(3) ?: continue
                    val t = SmsParser.parse(c.getString(1) ?: "", body, at) ?: continue
                    if (!t.debit) { credits++; continue }
                    if (id in ids) continue
                    if (t.ref.isNotEmpty() && !seen.add(t.ref + "|" + t.amount)) continue
                    pending.put(
                        JSONObject()
                            .put("id", id).put("at", at).put("date", t.date).put("amount", t.amount)
                            .put("merchant", t.merchant).put("bank", t.bank).put("account", t.account)
                            .put("ref", t.ref).put("kind", t.kind).put("cardBill", t.cardBill)
                            .put("text", body.take(TEXT_MAX)),
                    )
                    added++
                }
            }
        } catch (e: SecurityException) {
            // Revoked in Android settings since it was granted. status() says so; nothing to do here.
            logErr("sms: inbox not readable", e)
            return 0
        }
        // Scans are chronological and each appends in arrival order, so the front is the oldest.
        while (pending.length() > MAX_PENDING) pending.remove(0)
        save(pending)
        prefs().edit()
            // Nothing found on the first scan: pin the week so the window does not keep sliding.
            .putLong(CURSOR, if (newest > 0L) newest else since)
            .putLong(LAST_SCAN, now)
            .putInt(CREDITS, prefs().getInt(CREDITS, 0) + credits)
            .apply()
        if (added > 0 || credits > 0) log("sms: $added new debits, $credits credits ignored")
        return added
    }

    @Synchronized
    private fun load(): JSONArray =
        runCatching { JSONArray(file.readText()) }.getOrElse { JSONArray() }

    @Synchronized
    private fun save(a: JSONArray) {
        val tmp = File(file.path + ".tmp")
        tmp.writeText(a.toString())
        if (!tmp.renameTo(file)) { file.delete(); tmp.renameTo(file) }
    }

    private fun learned(): LinkedHashMap<String, String> {
        val out = LinkedHashMap<String, String>()
        val o = runCatching { JSONObject(prefs().getString(LEARNED, "{}") ?: "{}") }.getOrElse { JSONObject() }
        for (k in o.keys()) out[k] = o.optString(k)
        return out
    }

    private fun saveLearned(m: LinkedHashMap<String, String>) {
        // Insertion order is oldest first, so trimming the front forgets the merchants not
        // seen for longest. A household rarely has a hundred; this is a ceiling, not a plan.
        val it = m.keys.iterator()
        while (m.size > MAX_LEARNED && it.hasNext()) { it.next(); it.remove() }
        prefs().edit().putString(LEARNED, JSONObject(m as Map<*, *>).toString()).apply()
    }
}
