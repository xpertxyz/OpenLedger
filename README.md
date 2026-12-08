<p align="center">
  <img src="assets/logo/og-image.png" alt="Open Ledger" width="640">
</p>

<h1 align="center">Open Ledger</h1>

<p align="center">
  A warm, mobile-first household ledger — earnings, expenses, investments, recurring bills — shared with the people you actually live with.<br>
  PHP + MySQL + Google One Tap sign-in. No build step. Deploys to any shared host.<br>
  <em>The same PHP also ships as an offline Android app, with the ledger in a SQLite file on the phone.</em>
</p>

<p align="center">
  <a href="https://ledger.xpertxyz.com"><strong>🌐 Try it live at ledger.xpertxyz.com</strong></a>
</p>

<p align="center">
  <a href="#quick-start">Quick start</a> ·
  <a href="#self-hosting">Self-hosting</a> ·
  <a href="#local-development">Local development</a> ·
  <a href="#features">Features</a> ·
  <a href="#android-app">Android app</a> ·
  <a href="#architecture">Architecture</a> ·
  <a href="docs/DESIGN.md">Design spec</a>
</p>

> **Live instance disclaimer.** [ledger.xpertxyz.com](https://ledger.xpertxyz.com) is a real, running deployment you're welcome to use. **Data is not encrypted at rest** — see [`/terms`](https://ledger.xpertxyz.com/terms) inside the app. If that isn't OK for you, self-host in ten minutes with the [Quick start](#quick-start) below.

---

## Features

- **Add expense in three taps** — amount, category, done.
- **Expense** tab — the month's spending grouped by day with per-day totals + monthly category breakdown. Swipe left/right to change month.
- **Per-category monthly budgets** — set a limit per category and Expense shows spent / % used / left, turning red when you go over. Budgets **never block a spend**; they report, they don't police.
- **Sub-categories, one level deep** — nest "Rent" and "Maintenance" under "Household". Their spending rolls up into the parent's bar and counts against the parent's budget, with each child listed beneath it (plus a *Direct* line for the parent's own spend, so the lines always sum to the bar). Sub-categories carry no budget of their own.
- **Organise expense categories** screen — the one place expense categories are managed: rename, budget, nest, delete, and add. Renders as a tree, with each parent's children on a connector spine. It also merges one category's entries into another (recurring items follow, so nothing keeps posting into the category you just emptied).
- **Uncategorised is not a dead end** — expenses with no category, or whose category was deleted, are counted on that screen and can either be filed into a real category or deleted outright, behind a confirmation naming the exact count.
- **Earnings** grouped by month with a per-category breakdown (Salary, Interest, Other by default — add, rename and delete your own). The Earn tab summarises **this month / year to date / all time** and carries a rolling twelve-month **earned vs spent vs invested** chart, with a pie of the same window underneath giving each of the three its amount and share of the total.
- **Investments** grouped by month with per-type breakdown (SIP, Stocks, FD-RD, Gold, PPF-EPF, and any custom types you add).
- **Two views of Invest, one toggle** — *All time* is the default: everything ever put in, Active / Archived / Total, a twelve-month strip, and every entry grouped by month. *Monthly* is the Expense tab's shape applied to the same data — one month at a time with a day strip, per-type bars against their targets and the month's entries grouped by day. Swipe left and right to change month. Both carry a **type filter** over their entry list — pick a parent and its sub-types come with it, or narrow to one sub-type from the row that opens beneath. The person filter and the Active/Archived filter scope both, and the toggle keeps whatever you had set, type included.
- **Per-type monthly targets** — the investment side of a budget, and the opposite kind of number: a budget is a ceiling you would rather stay under, a target is a floor you are trying to reach. Set one on a type and Invest shows *this month* against it, what's left to go, and *target met* once you're there. Falling short is never coloured red — missing a target isn't the same news as going over a budget.
- **Sub-types, one level deep** — nest "Nifty 50" and "Small cap" under "SIP". Their money rolls up into the parent's bar and counts towards the parent's target, with each child listed beneath it (plus a *Direct* line for the parent's own money, so the lines always sum to the bar). Sub-types carry no target of their own.
- **Organise investment types** screen — the mirror of the expense one, and the only place types are managed: rename, target, nest, archive, delete, add, and merging one type's entries into another (recurring items follow, so nothing keeps posting into the type you just emptied). Deleting a type that still holds entries is refused unless the confirmation's **Also delete its entries** box is ticked — a box only the ledger owner is offered, since those entries may be anyone's; a parent's sub-types survive at top level, entries and all. Investments naming a type the ledger no longer has are counted there as **Unrecognised** and can be filed into a real one.
- **Archive an investment type** when a scheme ends — its entries stay logged but drop out of the active view. The Invest tab summarises **Active / Archived / Total**, and the list filters between them.
- **Yearly summary** — calendar year *or* Indian financial year (Apr–Mar), with a twelve-month earnings-vs-expenses-vs-investments chart, **Earned / Spent / Invested** totals, a *saved* line (earned − spent), income-source and category and type breakdowns, and per-month averages that divide by *elapsed* months so a year in progress isn't understated. Tap any month to open it in Expense.
- **Recurring items** that auto-post on their due date — expenses (rent, EMIs, subscriptions), earnings (salary, interest payouts) and investments (SIPs, RDs, auto-debits). Missed periods catch up in one sweep. Cascade delete of past auto-entries is optional per item.
- **Split a prepaid bill across the months it covers** — a year of health insurance or two years of hosting is paid once but *used* monthly. Enter the total, the length (6 months to 3 years) and the date you paid it, and an equal share posts to Expense every month in the category you picked. Months that have already gone by appear immediately; the item stops itself after the last one. The dialog previews the exact monthly share before you save. **Editable afterwards** — got the total or the start date wrong? Reopen it, restate the plan, and every share already posted to Expense is recalculated and re-posted to match.
- **Share a ledger with your family** — the owner generates an invite link that works **once** and dies after 30 minutes. Whoever opens it signs in with Google, joins the ledger, and keeps their own private one too; from then on sign-in offers a picker. Up to 10 people per ledger. Ledgers are named after their owner (“Priya”, not a third row called “Personal”), and the header always shows which one you're in — a wallet for your own, two figures for one shared with you.
- **Everyone sees everything, everyone owns their own entries** — every member reads the whole ledger, but can only edit or delete what they added. The ledger owner can edit anything. The controls are hidden where they wouldn't work, so the rule is visible rather than discovered by being refused.
- **Filter by person** — All / Me / Arjun pills at the top of Expense, Earn, Invest and the yearly summary, above everything they scope. Every total, bar and breakdown on the page follows the pick, and it survives month and year navigation. Only appears once a ledger is actually shared; on Expense, Earn and Invest the **+ Add** button shares that row, so a solo ledger still gets the row for the button alone.
- **"Me" means whoever is reading** — a name is shown from the viewer's side of the ledger, not the owner's. Your own row always reads *Me* whatever it is stored as, somebody else who signs in reads as their own account name, and a row nobody signs in as ("Appa", "Kids", a shared card) keeps whatever the household called it. Your row sorts first, so *Me* sits in the same place for everyone.
- **The owner files on anyone's behalf** — the person who keeps the books logs half of what the household spends, so they can name any member on an expense, earning, investment or recurring item. Everybody else files as themselves, whatever their form posts.
- **Editable everything** — every list row opens an inline edit modal, and on Expense the same dialog adds a new one without leaving the month you're reading. Rename a category or an investment type on its Organise screen and it reflects app-wide, entries and recurring items included.
- **Public landing page at `/`** for signed-out visitors — what the app is, drawn with inline SVG illustrations built from the design tokens. It loads no third-party script at all: Google Identity Services is pulled only on `/login`, so someone who never signs in never touches Google.
- **`/robots.txt` and `/sitemap.xml`** generated from the request host, so they're correct on any deployment with nothing to configure. The sitemap lists the landing page only — every app route redirects a crawler to `/login`, which is `noindex`.
- **Google One Tap sign-in** at `/login` — no passwords, no signup form, no account management surface.
- **Currency and number grouping belong to the ledger**, not to the reader — ₹10,00,000 or ₹1,000,000, one symbol, set once by the owner. A household keeps one set of books, so two people sharing it can never see the same row as ₹1,00,000 and $100,000.
- **Installable** — web app manifest + full app-icon set, so "Add to Home Screen" gets a real icon and standalone chrome on iOS and Android.
- **Themed dropdowns, list and all** — a `<select>` opens the app's own list rather than the OS widget, so the same tap looks the same in the browser and inside the Android WebView. The `<select>` is still what holds the value and submits, so nothing depends on the JavaScript being there.
- **Three themes, each in light and dark** — *Organic* (terracotta and sage on cream), *Harbor* (deep azure and teal on cool paper), *Plum* (berry and emerald on blush). Picked from the **Theme** panel in the side menu, applied the instant you tap — no reload, and the panel repaints under your thumb. Per-user, persisted, and remembered for the signed-out pages too.
- **CSRF-guarded**, rate-limited (10 sign-ins / 15 min, 60 POSTs / min per IP), data-caps enforced server-side.
- **Pagination** on expenses, earnings + investments, with SQL-side aggregates so month/all-time totals stay cheap.
- **In-app updates, in the app's own skin** — the Android build offers, downloads and installs its own updates through Play's flexible flow, with the offer card, the progress bar and the restart prompt drawn from the design tokens rather than by a Google-blue system sheet. The download runs in the background; the ledger stays usable throughout.
- **Runs offline as an Android app** — the same `index.php`, `lib.php` and `views.php`, served to a WebView by a PHP interpreter bundled in the APK, against a SQLite file in the app's private storage. No account, no server, nothing leaves the device. See [Android app](#android-app).
- **Expenses from bank SMS, on the phone** — switch it on from the drawer and the Android app reads the debit alerts your bank sends, each time it is opened, and offers them as a ticked list: amount, day, an editable line of text prefilled from the SMS (the merchant it names), and a category guessed from *your* category list, with one **Add** button. A debit that bought an investment — a mutual fund paid for once — can be filed under one of your investment types from the same picker, and lands on the Invest tab instead; broker and clearing-house debits (Groww, Zerodha, BSE, ICCL …) are guessed that way to begin with. Fix a guess once and that merchant is remembered. Each SMS is read exactly once; the messages themselves never leave the phone. Works on the phone's own ledger and on the online one alike.
- **No build step, no npm, no composer** — just PHP + MySQL + a stylesheet.
- **Investment goals** — from the profile drawer: a target (say ₹10 Cr), a monthly SIP with a yearly step-up, and low/base/high return assumptions. The app projects the path month by month, lays a milestone ladder over it (₹25 L, ₹50 L, ₹1 Cr …) with the month each is reached, and reads what you *actually* invested straight from the Invest tab. You log the portfolio's real value as a snapshot now and then; each one is judged ahead / on track / behind. Desktop-first dashboard with a fan chart (linear or log), planned-vs-actual bars, calendar or financial-year tables, and a print view.

## Screens

Captured from the Android build. The website renders the same pages — it adds Google sign-in
and ledger sharing, which the phone build compiles out.

<table>
  <tr>
    <td align="center"><img src="docs/screenshots/android/add.png" alt="Add an expense" width="240"><br><sub><b>Add — three taps, budget left in view</b></sub></td>
    <td align="center"><img src="docs/screenshots/android/expense.png" alt="Expense tab with budgets" width="240"><br><sub><b>Expense — day strip and budget per category</b></sub></td>
    <td align="center"><img src="docs/screenshots/android/earn.png" alt="Earnings" width="240"><br><sub><b>Earn — rolling 12 months and the mix</b></sub></td>
  </tr>
  <tr>
    <td align="center"><img src="docs/screenshots/android/invest.png" alt="Investments" width="240"><br><sub><b>Invest — active / archived by type</b></sub></td>
    <td align="center"><img src="docs/screenshots/android/recurring.png" alt="Recurring" width="240"><br><sub><b>Recurring — repeats and split bills</b></sub></td>
    <td align="center"><img src="docs/screenshots/android/year.png" alt="Yearly summary" width="240"><br><sub><b>Yearly summary — calendar or FY</b></sub></td>
  </tr>
  <tr>
    <td align="center"><img src="docs/screenshots/android/setup.png" alt="First run" width="240"><br><sub><b>First run — no account, ever</b></sub></td>
    <td align="center"><img src="docs/screenshots/android/expense-dark.png" alt="Expense in dark" width="240"><br><sub><b>Expense — dark</b></sub></td>
    <td align="center"><img src="docs/screenshots/android/earn-dark.png" alt="Earn in dark" width="240"><br><sub><b>Earn — dark</b></sub></td>
  </tr>
  <tr>
    <td align="center"><img src="docs/screenshots/android/goals.png" alt="Investment goals" width="240"><br><sub><b>Goals — one card per goal, with status</b></sub></td>
    <td align="center"><img src="docs/screenshots/android/goal.png" alt="A goal dashboard" width="240"><br><sub><b>Goal — target, value, plan, next rung</b></sub></td>
    <td align="center"><img src="docs/screenshots/android/goal-charts.png" alt="Projection and invested charts" width="240"><br><sub><b>Goal — the fan, and plan against ledger</b></sub></td>
  </tr>
  <tr>
    <td align="center"><img src="docs/screenshots/android/goal-year.png" alt="Year by year" width="240"><br><sub><b>Goal — year by year, calendar or FY</b></sub></td>
    <td align="center"><img src="docs/screenshots/android/goal-new.png" alt="New goal dialog" width="240"><br><sub><b>New goal — assumptions and what counts</b></sub></td>
    <td align="center"><img src="docs/screenshots/android/goal-dark.png" alt="A goal in dark" width="240"><br><sub><b>Goal — dark</b></sub></td>
  </tr>
</table>

<sub>Originals are 1344 × 2992 PNG in <a href="docs/screenshots/android/"><code>docs/screenshots/android/</code></a>. Google Play wants each side between 320 and 3840 px and an aspect ratio no taller than 2:1, so these need scaling or padding (they are 2.23:1) before they go on a listing. The earlier web-UI captures are still in <code>docs/screenshots/</code>.</sub>

<sub>Every figure in them comes from <code>tests/demo-seed.php</code> — fourteen generated months of household spending, thirty of investing against a nested type tree, and two goals with quarterly snapshots read off the projection. No real ledger appears anywhere in this repository.</sub>

---

## Quick start

The fastest path if you already have PHP 8.1+ and a MySQL/MariaDB running locally.

```bash
git clone https://github.com/xpertxyz/OpenLedger
cd OpenLedger

# 1) Create the database (empty; schema self-installs on first request)
mysql -u root -e "CREATE DATABASE homeledger CHARACTER SET utf8mb4;
                  CREATE USER 'homeledger'@'localhost' IDENTIFIED BY 'homeledger';
                  GRANT ALL PRIVILEGES ON homeledger.* TO 'homeledger'@'localhost';"

# 2) Point config at it
cp .env.example .env
# then edit .env — for local, set:
#   DB_HOST=127.0.0.1
#   DB_NAME=homeledger
#   DB_USER=homeledger
#   DB_PASS=homeledger
#   APP_DEBUG=1                 # enables dev-stub sign-in (skip Google OAuth locally)
#   GOOGLE_CLIENT_ID=YOUR_CLIENT_ID.apps.googleusercontent.com   # any placeholder is fine for dev

# 3) Serve
php -S 127.0.0.1:8152 router.php
```

Open <http://127.0.0.1:8152/> for the landing page, then **Sign in** (or go straight to <http://127.0.0.1:8152/login>) and click **Continue as dev user**.

> The dev-stub sign-in only activates when *both* `APP_DEBUG=1` **and** the Google client id is still the placeholder. Setting a real client id disables the stub — the way it should be in production.

---

## Self-hosting

Open Ledger is designed for typical PHP shared hosts (Hostinger, cPanel, Bluehost, DreamHost, etc). You need:

- PHP **8.1+** with PDO/MySQL enabled (default on all modern hosts)
- **MySQL 5.7+** or **MariaDB 10.3+**
- Apache with `mod_rewrite` (or LiteSpeed) — `.htaccess` is committed
- The ability to add a **cron job** (once daily is enough)
- A domain, and access to **Google Cloud Console** to create an OAuth client

### 1. Create a Google OAuth client

1. Visit <https://console.cloud.google.com/apis/credentials>.
2. Create Project → **Credentials** → **Create Credentials → OAuth 2.0 Client ID**.
3. Application type: **Web application**.
4. **Authorised JavaScript origins** — add your deploy URL (e.g. `https://ledger.example.com`) plus `http://localhost:8152` for local dev if you'll test that way.
5. No client secret is used (Google Identity Services doesn't need it for ID token flow). Copy the **Client ID** (looks like `1234567890-abcdef.apps.googleusercontent.com`).

> **Changing domains later?** The origin list is exact-match — no wildcards, and a subdomain change counts as a different origin. If you move the app, add the new origin *before* cutting over, or sign-in breaks for everyone with a silent `origin_mismatch` in the browser console. Keep the old origin listed until DNS has fully propagated.

### 2. Provision the MySQL database

In your host's control panel (Hostinger: hPanel → Databases → MySQL Databases), create:
- An empty database (e.g. `u123_ledger`)
- A user with all privileges on that database
- Note the host (usually `localhost` on shared hosting)

**No schema import needed.** The app creates its tables on the first request via `CREATE TABLE IF NOT EXISTS`.

### 3. Deploy the code

**Option A — Git deploy (recommended)**
Most hosts support automatic git deploys. Point their integration at your fork of this repo. Every push pulls into `public_html/`.

**Option B — SFTP**
Run `php index.php --preflight` locally first; it fails on anything that would break the deploy. Then upload everything to `public_html/` except:
- `.env` (create on server — see step 4)
- `data/` (created automatically — but see the writability note below)
- `docs/` (optional — only if you want the design spec on the server)
- `router.php` (only needed for `php -S` local dev)

Don't forget `manifest.webmanifest` and `assets/app-icon/` — without them the install icons 404.

> **Make sure `data/` is writable by PHP** (`chmod 755 data`). See the note under [Local development](#local-development) for why this one matters more than it looks.

### 4. Create `.env` on the server

In your `public_html/` root:

```
DB_HOST=localhost
DB_NAME=your_db_name
DB_USER=your_db_user
DB_PASS=your_db_password

GOOGLE_CLIENT_ID=1234567890-abcdef.apps.googleusercontent.com

# Leave APP_DEBUG unset (or 0) in production.
```

`chmod 600 .env` for good measure. The `.htaccess` already denies web access to dotfiles.

### 5. Add a daily cron job

For recurring bills/SIPs to auto-post reliably, run:

```
0 3 * * * /usr/bin/php /home/USER/public_html/index.php --cron
```

(Substitute your actual PHP path and web root. On Hostinger: hPanel → Advanced → Cron Jobs.)

The cron job:
- Sweeps only households with **due** recurring items (indexed query, cheap even at scale)
- Cascades through missed periods safely (capped at 120 iterations per item)
- Garbage-collects the `rate_limits` table

The sweep also runs opportunistically on every authed request as a fallback — the cron is belt-and-braces.

### 6. Visit the site

Hit your domain. The schema installs on the first request. Sign in with Google. Done.

### HTTPS behind a proxy

Serve the site over HTTPS. Many shared hosts and CDNs terminate TLS at a proxy and forward plain HTTP to PHP, so `$_SERVER['HTTPS']` is unset even though the visitor is on `https://`. The app therefore also honours `X-Forwarded-Proto` (and port 443) when deciding whether to set the session cookie's `Secure` flag and which scheme to use in canonical/OG URLs.

If your host does something non-standard, check `isHttps()` in `lib.php`. Getting this wrong means session cookies are sent without `Secure` and link previews point at `http://`.

---

## Local development

```bash
# From the repo root
php -S 127.0.0.1:8152 router.php
```

- `router.php` is a 4-line front controller for PHP's built-in server (serves static files as-is, delegates everything else to `index.php`). Only used locally — on real hosts, `.htaccess` handles this.
- Set `APP_DEBUG=1` in `.env` to make PHP errors show on-page (never do this in production).
- Self-check the CLI logic: `php index.php --selfcheck`
- Dry-run the cron sweep: `php index.php --cron`

- Gate a deploy: `php index.php --preflight` (syntax, schema columns/indexes, assets, config, `data/` writability)

To reset the DB during dev, delete the schema sentinel and drop the database:
```bash
rm -f data/.schema-ok-*        # glob, so it survives sentinel version bumps
mysql -u root -e "DROP DATABASE homeledger; CREATE DATABASE homeledger CHARACTER SET utf8mb4;"
# Next page load runs the fresh schema
```

> **`data/` must be writable.** The schema bootstrap writes the `SCHEMA_SENTINEL` file there once, then skips itself on every later request. If the directory isn't writable the sentinel never lands and **every request re-runs the full `CREATE TABLE` + `ALTER TABLE` set** — slow, and it floods the error log. `--preflight` fails loudly on this.

### Running it on SQLite

The app runs on MySQL *or* SQLite from the same source — SQLite is what the Android build uses
(see [ANDROID.md](ANDROID.md)). To run it that way locally, no MySQL required:

```bash
DB_DRIVER=sqlite DB_PATH=/tmp/ledger.db php -S 127.0.0.1:8152 router.php
```

A fresh SQLite file is created and brought up to the current schema on first request. Both
drivers must stay green before shipping:

```bash
php index.php --preflight                                        # MySQL
DB_DRIVER=sqlite DB_PATH=/tmp/t.db php index.php --preflight     # SQLite

# and the two must agree, byte for byte:
DB_DRIVER=sqlite DB_PATH=/tmp/t.db php tests/dual-driver.php > /tmp/a.txt
php tests/dual-driver.php > /tmp/b.txt
diff /tmp/a.txt /tmp/b.txt
```

`tests/dual-driver.php` exercises money totals, the date helpers, the rate-limit upsert, invite
expiry and the recurring catch-up sweep, all inside a transaction it always rolls back — safe to
point at a real database.

Take a consistent backup of a SQLite ledger (never copy the file — it has a live WAL):

```bash
DB_DRIVER=sqlite DB_PATH=/tmp/ledger.db php index.php --backup /tmp/snapshot.db
```

> **`APP_TZ` matters.** Every date is now computed by PHP, not by the database. It defaults to
> `Asia/Kolkata`; before, PHP ran in UTC and an expense added between midnight and 05:29 IST
> filed under the previous day.

### Filling a ledger with demo data

`tests/demo-seed.php` writes fourteen months of plausible household money — ~500 expenses across
every category, salary and freelance earnings, SIPs, five recurring items, three people, budgets
on the parent categories. It is what every screenshot above was taken against.

```bash
# a throwaway SQLite ledger to look at
DB_DRIVER=sqlite DB_PATH=/tmp/demo.db php tests/demo-seed.php
DB_DRIVER=sqlite DB_PATH=/tmp/demo.db php -S 127.0.0.1:8152 router.php
```

It refuses to run against a household that already has expenses unless you pass `--force`, and
it lives in `tests/` — which `.htaccess` and `router.php` both deny over HTTP — so no demo-data
code ever ships inside the app.

---

## Android app

The phone app is not a rewrite. Gradle copies `index.php`, `lib.php`, `views.php`,
`config.php`, `router.php`, `design-tokens/` and `assets/` straight out of this repository into
the APK; a PHP interpreter bundled as `libphp.so` serves them over loopback to a WebView. If it
isn't in the web app, it isn't in the phone app.

| | |
|---|---|
| Database | one SQLite file in the app's private storage |
| Account | none — `HL_GOOGLE_SIGNIN=0`, so there is no login screen at all |
| Sharing | compiled out — `HL_SHARING=0`, invite routes 404 |
| Lock | the phone's own fingerprint / face / PIN, on every launch and every resume |
| Backup | optional, to the user's **own** Google Drive `appDataFolder`, daily via WorkManager |
| Bank SMS | optional — debit alerts read on the phone, offered as a ticked list, filed through the same `createExpense()` as the Add tab |
| Release size | 4.7 MB APK — 7.5 MB interpreter, 2.3 MB dex after R8 |

- **First run asks for a name and a ledger name**, and creates nothing until it is answered. It
  says plainly on that screen that there is no account, no server, and no copy anywhere else.
- **Backups can be sealed with a passphrase** (AES-GCM, PBKDF2-HMAC-SHA256, 210k iterations)
  before they leave the device, so not even Google can read them. Forget it and the backup is
  gone — the UI says so before you set one.
- **Recurring items need no background job**: the first request after the app opens runs the
  catch-up sweep, so a phone that was off for a month files that month on launch.

Build it, and the whole story of what was hard about it, in **[ANDROID.md](ANDROID.md)**.

Any device can be signed in with a **six-digit code** instead of Google — a work laptop, a
shared tablet, a watch. Mint one from the profile drawer and enter it at `/pair`; disconnect it
from the same place, which signs it out on its next page load. Watch codes are deliberately
narrower than device codes: they can read a total and add a spend, and nothing else.

There is also a **Wear OS app** (`android/wear`) — a tile one swipe from the watch face showing
today's spend, and an Add button that files an expense in a couple of seconds. It is a client
of the *website*, not of the phone app: pair it with a six-digit code from the profile drawer
and it talks to the same ledger a browser does, over the phone's Bluetooth proxy when the watch
has no network of its own. See **[WEAR.md](WEAR.md)**.

```bash
./android/build-php.sh          # cross-compile PHP + SQLite (once)
cd android && ./gradlew assembleDebug
```

---

## Architecture

Small, single-language, single-file-ish. The whole app is five PHP files.

| File | Role |
|---|---|
| `index.php` | Front controller — routes, POST handlers, CLI modes (`--cron`, `--selfcheck`). |
| `lib.php` | Schema, migrations, DB bootstrap, session/CSRF helpers, rate limiter, Google ID-token verifier, recurring sweep. |
| `views.php` | All rendering — layout wrapper, per-page render functions, right-side profile drawer, shared confirm & edit modals. |
| `config.php` | `.env` loader + config array. User-editable. |
| `router.php` | Local-dev front controller for `php -S`. Not used on real hosts. |
| `.htaccess` | Rewrites everything through `index.php`, denies raw access to internals, sets security headers. |
| `design-tokens/styles.css` | The Organic design system — colours, type, spacing, radii, shadow tokens + component classes (`.btn`, `.card`, `.tag`, `.dialog`, `.input`). Linked directly, never rebuilt. |
| `manifest.webmanifest` | Web app manifest — name, standalone display, theme colours, install icons. |
| `assets/app-icon/` | App icon: SVG source + PNGs at 16/32/180/192/512. Favicon, apple-touch-icon, and Android install icons. |
| `assets/icons/`, `assets/logo/` | Reference SVG icons (Lucide) + wordmark and OG image. **Note:** the app renders icons from the inlined `SVG_SPRITE` constant in `views.php`, not from `assets/icons/` — edit the sprite to change what's on screen. |

### Data model

```
households ─┬─ users        (Google-authenticated, one per person)
            ├─ members      (attributable spender per entry)
            ├─ categories   (expense categorization; defaults + custom; `budget` = monthly cap, 0 = none;
            │                `parent_id` = sub-category, one level, always budget 0)
            ├─ investment_types    (SIP, Stocks, ...; editable; `archived` hides its entries;
            │                       `target` = monthly aim, 0 = none; `parent_id` = sub-type,
            │                       one level, always target 0)
            ├─ earning_categories  (Salary, Interest, Other; fully editable, min one)
            ├─ expenses     (fact table, indexed on (household_id, date))
            ├─ investments  (fact table, indexed on (household_id, date))
            ├─ earnings     (fact table, indexed on (household_id, date))
            ├─ recurring    (kind: 'expense' | 'earning' | 'investment' — auto-posts to the right table;
            │                `end_date` NULL = repeats forever, set = a split bill that stops there)
            └─ goals        (a target and the assumptions that reach it: corpus, monthly SIP, step-up,
                │            low/base/high returns, horizon, which types and whose entries count.
                │            Nothing derived is stored — change an assumption and every figure moves)
                ├─ goal_snapshots   (what the portfolio was worth on a day, typed in from the broker —
                │                    the one fact about a goal the ledger cannot compute)
                └─ goal_milestones  (a row exists only to hold what the default ladder cannot:
                                     a custom amount, or a hand-set achieved date)
rate_limits (bucket, hits, window_end)  — GC'd by cron
```

Expenses, earnings and investments each carry a nullable `recurring_id` FK so cascade delete of a recurring item can optionally sweep every auto-posted entry it created.

`recurring.category_id` is read against whichever category table the row's `kind` implies — `categories` for an expense, `earning_categories` for an earning — and is re-validated against that table on every save, so switching kind can never carry an id across.

Schema changes are additive and idempotent: append to the `MIGRATIONS` array in `lib.php` and bump the `SCHEMA_SENTINEL` constant beside it. Each statement runs independently, and a duplicate-column error is logged and skipped, so re-running is safe. The bootstrap deletes superseded sentinels after writing the new one, so `data/` holds exactly one and it always names the live schema — `--preflight` reports that filename, and warns if older ones reappear.

**Indexes.** Every list query is `(household_id, date)`; every "how many entries per category/type" count is `(household_id, category_id)` or `(household_id, type)`. The second family matters more than it looks: those counts group on a column `ix_household_date` doesn't hold, so without them MySQL reads the household's entire table and sorts it — and two of them run on *every* page, feeding the profile drawer's confirmation dialogs. Measured on 20k expenses before adding them, `EXPLAIN` reported `key=NULL, rows=19785`; after, all five are covering index scans. If you add a query that groups or filters on a new column, check `EXPLAIN` says `Using index` and add the index in the same commit — `--preflight` asserts every index the app depends on.

A few behaviours worth knowing:
- **A split bill is a recurring item with a stop date, not a new entity.** "Split a bill" on the Recurring tab divides one prepaid total into equal monthly shares and stores a single ordinary `kind = 'expense'`, `frequency = 'monthly'` row whose `next_date` is the day you paid and whose `end_date` is the last instalment. The normal sweep does the rest: it back-fills every month from the payment date to today in one pass and then stops, because both the sweep's probe and its loop test `end_date`. Two consequences worth stating. First, the shares are rounded to the paisa, so an uneven division (10,000 over 12 months) can miss the total by a few paise — the dialog previews `per × months` before you save rather than reporting the drift afterwards. Second, month arithmetic clamps: `addMonths()` turns Jan 31 + 1 month into Feb 28, where PHP's own `+1 month` returns Mar 3 and silently skips February. `advanceDate()` routes through it, so *every* monthly recurring item posts twelve times a year, split or not.
- **The crawler files are answered before the session starts.** `/robots.txt` and `/sitemap.xml` are handled at the top of `index.php`, ahead of `session_start()` and the DB connect, so a Googlebot fetch mints no session file and sets no cookie. Both are built from `originUrl()`, which honours `X-Forwarded-Proto`, so behind the TLS proxy they emit `https://` — Search Console treats `http` and `https` as different properties, and a sitemap that names the wrong scheme lists a URL the property doesn't own. `robots.txt` carries no `Disallow`: blocking the app paths would also block the stylesheet, and Google renders the landing page before judging it.
- **Signed out, there are exactly four public routes.** `/` renders the landing page, `/login` the Google gate, `/terms` the terms, and `POST /signin` takes Google's callback. Every other path redirects to `/login` rather than quietly rendering the gate in place, so a signed-out deep link doesn't sit at a URL that will mean something else once you sign in. Signed in, `/login` redirects to `/`; signing out lands on `/login`. Both public pages default to the OS dark preference via `prefers-color-scheme` — a visitor has no `users` row to read. The landing page's theme button overrides that, stored in `localStorage` as `ol-theme` + `ol-palette` and replayed by an inline `<head>` script on both pages so an explicit choice never flashes the other theme. The media query is scoped to `:root:not([data-theme])`, which is what lets an explicit *light* choice win on a dark OS; without it the query would outrank the stored preference. No stored value means system, and that path needs no JavaScript.
- **A theme is two attributes on `<html>`, and every palette ships in the page.** `THEMES` in `views.php` holds three palettes x light/dark; `themeCss()` writes all six as `[data-palette][data-theme]` blocks, so switching is `data-palette` + `data-theme` rewritten in place — instant, nothing fetched, nothing re-rendered. The `POST /theme` that follows only records the choice for the next page and answers `204`; losing it costs a preference, not the page you were on. Which card reads as selected is CSS off the same two attributes, so the picker cannot disagree with the app around it. Harbor and Plum are generated in OKLCH on the **same lightness scale and chroma arc as Organic** — only the hues move, which is why every component works untouched across all three: `--color-accent-700` carries the same visual weight whichever palette is on. Organic needs no block of its own for light: `design-tokens/styles.css` `:root` *is* Organic, so "no attribute" already renders it, and preflight checks that every other palette defines the full variable set (a missing one wouldn't fall back — the previous palette's value would stay on the page).
- **"Uncategorised" has one definition.** `category_id IS NULL` *or* pointing at a row that no longer exists — both render identically, so `uncategorisedWhere()` in `lib.php` is the single predicate the Expense bucket, the on-screen count, the file-away move and the bulk delete all share. Two definitions would mean the number on the button disagrees with what it touches.
- **Adding and editing use the same modal.** Investments, earnings and recurring items all open a `<dialog>` from an outlined **+ Add** pill that sits at the end of the filter row, rather than re-rendering the page with an inline form. The `?new=1` URLs still work and land with the dialog open, so old links and the back button behave. Cases that block adding — every investment type archived, no earning categories — explain themselves inside the dialog instead of as a card on the page.
- **Every structural change confirms first, and the dialog names the consequence.** Deletes, bulk moves, and both directions of nesting go through the shared `askConfirm()` dialog, whose body states the actual outcome — how many entries move, whether they survive, what budget a sub-category gives up. Only same-tap edits (rename, budget, currency, theme) submit straight through. That dialog posts `_csrf` + `id` + `back` and nothing else, which is why lifting a sub-category out needs no extra route: a missing `parent_id` already reads as "top level". Actions carrying more state — the two-select move and nest forms — bring their own `<dialog>`.
- **Sub-categories are one level and budget-free.** `categories.parent_id` points at a top-level category in the same household; a row that has children can't be given a parent, and a row that has a parent can't be given children. Assigning a parent zeroes the child's budget — the household budget total sums top-level budgets only, so a child holding its own would double-count. Deleting a parent promotes its children to top level rather than stranding them.
- **Earning categories are referenced by id, not by name** (`earnings.category_id`), so renaming one needs no cascade and deleting one leaves its earnings logged but *Uncategorised*. The last remaining category can't be deleted — the add form picks from that list.
- **Investment types are referenced by name, not by id** (`investments.type` and `recurring.type` both store the string). That one difference from `categories` shapes every tool on the Organise investment types screen: a rename has to cascade into *both* fact tables, moving entries rewrites the name rather than repointing an FK, and two types may not share a name — `typeNameTaken()` refuses it, because a duplicate would make the rollup, the archive filter and the rename cascade all ambiguous. A row can still name a type this ledger no longer has (a restore from an older backup will do it); `unknownTypeWhere()` is the single predicate behind the **Unrecognised** count and the move that files it away, the same way `uncategorisedWhere()` works for expenses.
- **Sub-types mirror sub-categories, and roll up by name.** `investment_types.parent_id` is the same one-level rule with the same target-clearing on nest. `rollupTypes()` folds a child's money onto its parent for the Invest bars, but only when the parent passes the *same* archived/active filter — otherwise an "active" view could print an archived type's name over somebody else's money.
- **A target is measured against the month, not the lifetime.** In the all-time view the Invest bars total everything ever put in, which no monthly figure can be compared to, so a type carrying a target gets one extra grouped scan of the current month to sit against it. The monthly view needs no such scan — its bars and its targets already measure the same window.
- **The Invest views are two renderers, not one with branches.** `renderInvest()` answers "what have we built up" and `renderInvestMonth()` answers "what did we put in this month"; they share the data helpers and `investDialogs()`, because the two differ in what they summarise and never in how you enter or correct an entry. `?v=m` selects the monthly one and *nothing* selects the all-time one, so every link that predates the split still lands where it always did.
- **Archiving is per *type*, matched by name.** Archiving hides a type's entries from the active view and removes it from the *add* pickers, but keeps it in the *edit* pickers so existing entries stay editable.
- **A recurring item keeps posting into an archived type.** Nothing is silently stopped — the archive confirmation says so and points you at the Recurring tab.
- **A name is rendered from the reader's side.** `members.name` is one stored string, so an owner who calls their own row "Me" was showing everyone else their word for themselves. `memberLabel()` resolves it per viewer instead: your own row is *Me*, a row with a login is that person's account name, and only a row nobody signs in as uses the stored string. That is also why the "Names on entries" card on `/ledgers` only offers a rename box for unlinked rows — for the others it would edit a string nothing displays.
- **The owner may file an entry under any member; nobody else may.** `attributableMember()` is the single server-side rule and `attributableIds()` its view-side twin, so a picker never offers a name the server would refuse. For a member the posted `member_id` is ignored entirely and replaced with their own linked row.
- **A goal stores assumptions, and nothing it can work out for itself.** `goals` holds the target, the corpus you began with, the monthly SIP and its step-up, three annual return rates and a horizon. Every figure on the page — the fan, the milestone dates, "planned today", the year table — is recomputed from those on each render by `goalProject()`, a pure function asserted against a reference workbook in `goalsSelfcheck()`. So correcting a return rate moves every date and every value at once, and there is no cache to go stale and no second copy to disagree. The two things it genuinely cannot derive are stored: what the portfolio is actually worth (a snapshot you type in) and a milestone date you set by hand.
- **What a goal counts is read from the ledger, and a type brings its sub-types.** "Actual in" and "Invested" are a `SUM` over `investments` since the goal's tracking start — the household already logs every rupee on the Invest tab and a goal never asks for it twice. The filter is by type *name*, like everything else that touches `investments.type`, and `goalTypeNames()` expands a ticked parent to its children before the query runs. Ticking "Equity" therefore counts the SIP and the Stocks filed under it, which is what the type already means everywhere else: `rollupTypes()` folds the same child into the same parent's bar on the Invest tab. Matching names literally would report a household behind on a goal it is meeting, and the Assumptions card lists the expanded set rather than what was ticked so the two can never quietly differ.
- **"Planned in" and "Actual in" are both contributions; the corpus is in neither.** The starting corpus was already there before the plan began, so counting it on the planned side and not the actual side would make every year look like a shortfall that never happened. Both columns are money added since tracking started, which is also what the *Invested* tile has always compared. The corpus is where the value columns (low/base/high) begin, and the projection chart's dashed line says "Planned in + corpus" because that is the baseline it draws.
- **A snapshot is judged against its own month, not against today.** `goalStatus()` compares the value you typed to the projection row for the month it is dated in: below `band_low ×` the low path is *behind*, above the high path is *ahead*, anything between is *on track*. That is what lets an old snapshot keep the verdict it earned instead of being re-judged against a path that has since moved on, and it is why the year table can print a status per year rather than one for the goal. A snapshot older than 45 days gets a *stale* tag on the card — the status is only as current as the number behind it.

### Security

- **Auth**: Google Identity Services (One Tap + fallback button). ID token verified server-side against Google's `tokeninfo` endpoint (audience, issuer, expiry, `email_verified` checked).
- **Sessions**: `HttpOnly` + `SameSite=Lax` + `Secure` (on HTTPS) cookies, `session_regenerate_id(true)` on login, `use_only_cookies` + `use_strict_mode`.
- **CSRF**: Session-scoped token on every POST form (`hash_equals` compared). Google's own `g_csrf_token` double-submit for the sign-in callback.
- **Rate limiting**: Atomic per-IP upsert (`INSERT ... ON DUPLICATE KEY UPDATE`) — 10 sign-ins / 15 min, 60 POSTs / min. Returns `429` with `Retry-After`.
- **Data caps**: Amounts, note lengths, per-household counts (200 expenses/day, 1000 investments, 2000 earnings, 100 recurring, 100 categories of each kind, 20 members) enforced at insert time. Bulk category moves are scoped to the signed-in household on both sides.
- **Household scoping on writes**: category, type and member ids arrive from `<select>` fields, so every one is re-checked against the signed-in household before it is stored (`ownedId()`); a forged id degrades to *uncategorised* instead of attaching to another household's row. Attribution has a second rule on top of scoping — `attributableMember()` decides whose name an entry may carry, and a member's posted `member_id` is discarded in favour of their own linked row.
- **SQL**: PDO prepared statements with `EMULATE_PREPARES=false`.
- **XSS**: `htmlspecialchars` on every output; JSON payloads inside `onclick=""` attributes go through both `json_encode` and `h()`.
- **Redirects**: post-submit targets come from a `back` form field, so every redirect is validated same-site — root-relative paths only, no `//host`, no absolute URLs, no CR/LF header injection.

Full audit and disclosures live in `docs/DESIGN.md` and the `/terms` route in-app.

### What's intentionally missing

Open Ledger is **not** encrypted at rest. Anyone with database access can read your entries. Self-host if that isn't OK.

No analytics, no third-party trackers, no ad SDKs. The only outbound request the app makes is to Google's `tokeninfo` endpoint at sign-in time.

---

## Contributing

Fork, PR. Keep the ponytail — new features prefer the simplest thing that works. Do not add build steps, package managers, or dependencies unless the alternative is worse.

Coding style:
- No frameworks. Plain PHP with `<?php ?>` templates in `views.php`.
- One file per concern (rendering, routing, helpers).
- Add server-side validation for every user input at the trust boundary.
- Add an assertion to `php index.php --selfcheck` if a helper has non-trivial branching. Prefer extracting the branch into a pure function so it *can* be asserted — `investmentFilterSql()` and `safeRedirectTarget()` exist for exactly that reason.

---

## License

MIT. See [LICENSE](LICENSE).

---

<p align="center">
  Built by <a href="https://xpertxyz.in"><strong>XpertXYZ</strong></a> — digital solutions across platforms.<br>
  <sub>Live at <a href="https://ledger.xpertxyz.com">ledger.xpertxyz.com</a> · Source at <a href="https://github.com/xpertxyz/OpenLedger">github.com/xpertxyz/OpenLedger</a></sub>
</p>
