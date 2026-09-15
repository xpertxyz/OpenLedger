<!-- Status: BUILT on 15 Sep 2026, on branch offilineMode. This is the plan the work followed;
     the "What was verified" section records what was actually checked on this machine. -->

# Expenses from transactional SMS

## Context

Every Indian bank, card and UPI provider sends a plain SMS for each debit. The phone app can
read those, pick out the debits, guess a category from the household's own list, and offer
them as a ticked list with one **Add** button — so a day of spending becomes one tap instead
of ten forms. The user asked for this to work identically on the phone's own ledger and on the
online (website) ledger, to read each SMS exactly once, and to use an on-device Google model if
the SMS turned out to need one.

Decisions taken:

| Question | Answer |
|---|---|
| Where the SMS are read | **Natively, in Kotlin**, on app open. Content provider `content://sms/inbox`, never the network. |
| Where the list is drawn | **In views.php**, like the backup, watch and ledger-switch panels: one design system, one page for both ledgers. |
| How rows get into the ledger | `POST /sms/add` → `createExpense()` per row, the same function the web form and the watch use. |
| Both ledgers | The page is the same PHP in both modes; the bridge (`window.HLSms`) is injected into the WebView whichever site it shows. Online mode works once the website is deployed with this views.php. |
| Read once | A cursor (`date` of the newest SMS processed) in SharedPreferences. Each scan reads `date > cursor`. Candidates are kept in a file until added or skipped, so closing the app loses nothing and re-reads nothing. |
| First run | Goes back **7 days**, then only forward. |
| AI model | **Not shipped.** See "Why no model" below. |

## What was verified rather than assumed

- **The bridges are page-independent.** `MainActivity` calls `addJavascriptInterface` on the
  one WebView, and `HLMode`/`HLSync` are already read by both the local PHP and the website's
  drawer. `HLSms` follows the same pattern, gated on `window.HLSms` rather than a `FEATURE_`
  flag (preflight checks this for `mode-switch`; a check was added for `sms-panel`).
- **A JavascriptInterface is exposed to every page the WebView loads**, including Google's
  sign-in in online mode. `SyncBridge.promote()` guards on `activity.onSite()`. Every method here
  that hands SMS text to a page does the same, from a URL tracked on `onPageStarted` because
  `WebView.getUrl()` may not be called from the JS bridge thread.
- **`createExpense()` accepts a `date`** (`requireDate`), a `category_id` that must belong to
  the household (`ownedId`), a note ≤ 200 chars, and enforces `expenses_per_day_max` = 200.
- **Default categories** are Groceries, Rent, Utilities, Dining Out, Transport, Health,
  Shopping, EMI / Loans, Subscriptions, Credit Card Bill, Entertainment, Education, Other — so
  the built-in merchant table maps onto them out of the box, and onto renamed ones by synonym.
- **Preflight baseline** before the change: 151 passed on MySQL, 149 on SQLite, 0 failed.
- **Play policy.** `READ_SMS` is a restricted permission. Play's SMS/Call-log policy lists
  personal-finance transaction parsing as a permitted use, but the Play Console permissions
  declaration form must be filled in at the next release, and the Data Safety form must
  declare SMS as collected and not shared. Noted in ANDROID.md; not something code can do.
- **Emulator SMS injection.** `adb emu sms send <sender> <text>` delivers a real SMS into the
  emulator's inbox, so the whole path can be exercised without a SIM.

## The shape

```
 onResume ─► SmsBridge.scan()  (IO thread)
              │  ContentResolver: inbox, date > cursor
              │  SmsParser.parse(sender, body, at) ─► SmsTxn? (debit/credit, amount, merchant …)
              │  debits → pending file (json), cursor = max(date)
              ▼
         new candidates?  ──yes──►  web.loadUrl(origin + "/sms")
                                              │
                                     views.php renderSmsReview()
                                              │  HLSms.pending(categoriesJson)
                                              │    └ SmsCategorizer: learned map → merchant table → synonyms
                                              │  rows: [✓] merchant · date · amount · <select category>
                                              ▼
                                     Add N checked ─► POST /sms/add ─► createExpense() × N
                                              │
                                     HLSms.done(added, skipped) → learn merchant→category, drop from pending
```

### Kotlin (`android/app`)

| File | What |
|---|---|
| `SmsParser.kt` | Pure Kotlin. Rejects phone-number senders, OTPs, promos, reminders, failures. Finds the transaction amount (not the balance), the direction, merchant, account tail, reference, the date in the text, the channel (upi/card/atm/transfer/bank) and whether a bank debit is a credit-card bill. |
| `SmsCategorizer.kt` | Pure Kotlin. Suggests one of the household's category **names**: learned merchant first, then a merchant-keyword table, then synonyms of the category names, then Other. |
| `SmsBridge.kt` | The `HLSms` JavascriptInterface: `status`, `enable`, `disable`, `scan`, `pending`, `done`. Holds the cursor, the pending file and the learned map. |
| `MainActivity.kt` | Registers the permission launcher, injects `HLSms`, scans on resume, opens `/sms` when the scan found something new, tracks the page URL for the guard. |
| `AndroidManifest.xml` | `READ_SMS`. |
| `src/test/…/SmsParserTest.kt`, `SmsCategorizerTest.kt` | JVM tests over a corpus of bank/card/UPI formats and the things that must be rejected. |

### PHP

| Where | What |
|---|---|
| `index.php` | `GET /sms` → `renderSmsReview()`. `POST /sms/add` → loop `createExpense()` in one transaction, answer JSON. Preflight: the route uses `createExpense()` and no direct INSERT; the drawer panel is gated on the bridge, not a flag; the bridge guards `pending()` with `onSite`. |
| `views.php` | `renderSmsReview()` (the list, the sticky Add bar, empty state), the drawer's "Transactions from SMS" panel (turn on / off, what is waiting, last scan), and a pill on every page while candidates wait. |

### Why no model

Indian transactional SMS are DLT-registered templates: a currency, a verb (debited / spent /
sent / withdrawn), an account tail, a counterparty and a reference, in a handful of orderings
per bank. A regex parser with a test corpus reads them deterministically, in microseconds, on
every device, with nothing to download. The hard part is not reading the SMS but naming the
category for `q1234567@ybl`, and no small model knows that either — the household does, which
is what the learned merchant→category map is for: correct one row once and every later payment
to that merchant lands right.

The one Google model that would genuinely help is Gemini Nano through the ML Kit GenAI Prompt
API, for classifying a merchant name into the household's categories. It was left out because
it only runs on Pixel 9 / Galaxy S25-class devices, cannot be exercised on an emulator or in a
JVM test, and would sit behind the same review list either way. Add it when real-phone data
shows the keyword table missing often; the hook is `SmsCategorizer.suggest()`, which already
takes the household's category names.

## Verification gates

1. `cd android && gradle :app:testDebugUnitTest` — parser corpus and categorizer.
2. `php index.php --preflight` and `DB_DRIVER=sqlite DB_PATH=/tmp/t.db php index.php --preflight`.
3. `php tests/dual-driver.php` under each driver — byte-identical.
4. Emulator: build, install, seed a ledger, `adb emu sms send`, open the app → `/sms` shows the
   rows with the right categories ticked → Add → History shows them → reopen: nothing re-offered.
