# Open Ledger on Android

The same PHP that runs the website runs on the phone. There is no second implementation of the
ledger, no rewrite, and no API between them — the Android app bundles a PHP interpreter, serves
`index.php` to itself over loopback, and shows the result in a WebView.

The data lives in one SQLite file inside the app's private storage. Nothing is sent anywhere
unless the user turns on Drive backup, and then it goes to their own Drive.

---

## How it fits together

```
  MainActivity ──> WebView ──http://127.0.0.1:<random>──> libphp.so (php -S)
                                                              │
                                                        index.php / lib.php / views.php
                                                              │
                                                     filesDir/ledger.db  (SQLite)
```

| Piece | Where |
|---|---|
| PHP interpreter | `android/app/src/main/jniLibs/arm64-v8a/libphp.so` (built, not committed) |
| The app's PHP | copied into assets from the repo root at build time — a **named list**, `phpAppFiles` in `android/app/build.gradle.kts` |
| Database | `filesDir/ledger.db` |
| Configuration | process environment, set by `PhpServer.kt` |

**Adding a PHP file means adding it to that list.** The APK does not take the repo wholesale, so a
new file that `index.php` requires and `phpAppFiles` does not name is a fatal at require time on
the phone and nowhere else: every page answers 500 and the WebView shows
`ERR_HTTP_RESPONSE_CODE_FAILURE` without naming the file. The website stays perfectly healthy,
because the server has it. `--preflight` now cross-checks the list against every
`require __DIR__ . '/x.php'` in the app, so the miss is a failed gate rather than a bricked
install — but the list is still the thing to edit.

---

### Where the watch fits

The Wear OS module at `android/wear` is its own app, and it reads one of two ledgers, chosen in
its settings. See [WEAR.md](WEAR.md).

- **Online**: an HTTPS client of the **website**, so it reads and writes the MySQL ledger. This
  needs nothing from `android/app`: Wear OS proxies TCP through the paired phone by itself.
- **Phone**: the SQLite ledger on this phone. Loopback does not leave the device, so the watch
  asks over the Data Layer instead. `LedgerWearService` answers by running
  `index.php --wear-summary` / `--wear-add` through `PhpServer.cli()`, which works with the app
  closed. The phone advertises the `open_ledger_phone` capability (`res/values/wear.xml`), and
  `WearBridge` lists the paired watches in the drawer when `HL_WEAR=1`.

Both modes return the same JSON, from the same `watchSummary()` and `createExpense()`. They are
separate ledgers, though: switching modes moves no data between them.

## Build

### 1. The interpreter

```bash
./android/build-php.sh
```

Downloads SQLite and PHP, cross-compiles both with the NDK, and writes
`app/src/main/jniLibs/arm64-v8a/libphp.so` — **7.5 MB**, giving a **10 MB** APK. Takes several
minutes; only needs rerunning when the PHP version changes.

Five things in that script are not obvious, and each one was a failed build before it was a
line of script:

- **The binary is named `libphp.so` even though it is an executable, not a library.** Since
  Android 10, an app may not execute anything from its writable data directory (W^X). The one
  place that stays executable is the extracted native-library directory, and the packager only
  extracts files matching `lib*.so`. Hence the name, and hence `android:extractNativeLibs="true"`
  in the manifest — set it false and the binary stays compressed inside the APK and cannot run.
- **SQLite has to be cross-compiled first.** PHP has not bundled a copy since 7.4, so
  `--with-pdo-sqlite` fails late with `sqlite3.h file not found` unless a target-built
  `libsqlite3.a` already exists.
- **DNS is compiled out by patching `main/php_config.h` after configure.** Android's bionic libc
  omits the BIND resolver API, so `ext/standard/dns.c` will not compile. `config.cache` cannot
  fix it because PHP's own `PHP_CHECK_FUNC` macro `unset`s those cache variables before testing
  — the generated header is the only place left to say no. The app resolves no hostnames.
- **`getdtablesize()` does not exist in bionic** and is not merely hidden — it is absent from the
  NDK headers. PHP reaches for it under `#ifdef HAVE_UNISTD_H`, which is true on Android and
  still wrong. Patched to `sysconf(_SC_OPEN_MAX)`, which answers the same question.
- **`mblen()` is missing too**, and only shows up at link time. `mbrlen(ptr, len, NULL)` is the
  same function with an internal static state — which is what PHP already uses on its
  `_REENTRANT` path a few lines above the one that breaks.
- **mbregex is disabled** because it needs oniguruma; the app only calls `mb_strlen`/`mb_substr`.

Extensions built: `pdo`, `pdo_sqlite`, `sqlite3`, `mbstring` (no mbregex — the app only calls
`mb_strlen`/`mb_substr`), `session`, `filter`, `ctype`, `tokenizer`, `hash`, `pcre`.
No OpenSSL: the local build has Google sign-in off, so nothing verifies an ID token.

### 2. The APK

```bash
cd android && gradle assembleDebug      # testing
cd android && gradle bundleRelease      # what goes to Play
```

### Size

| | |
|---|---|
| Debug APK | 10 MB — unminified, for testing only |
| **Release APK** | **4.7 MB** — arm64, what a user downloads |
| Release AAB | 5.5 MB — the upload artifact, not a download |
| Installed on device | ~12 MB |

Installed is larger than downloaded because `useLegacyPackaging = true` extracts the interpreter
uncompressed so it can be executed — that is the same requirement that forces the `libphp.so`
name, not waste.

Inside the release APK, uncompressed:

| | |
|---|---|
| PHP interpreter | 7.5 MB |
| dex (Kotlin + Drive libraries) | 2.3 MB |
| the app itself (PHP + CSS) | 547 KB |
| resources | 214 KB |

R8 takes the dex from **14.2 MB to 2.3 MB** — the Drive client libraries are enormous and this
app calls a sliver of them. That is the entire difference between the debug and release builds;
the interpreter cannot shrink further without dropping extensions the app uses.

`proguard-rules.pro` keeps back what R8 cannot see being used: the API client's `@Key`-annotated
model fields, WorkManager's reflective worker construction, and `BackupBridge`'s
`@JavascriptInterface` methods. Without the last one the backup panel's buttons would work
perfectly in debug and silently do nothing in release.

Gradle copies `index.php`, `lib.php`, `views.php`, `config.php`, `router.php`,
`design-tokens/` and `assets/` out of the repo root into the APK assets. **It deliberately
excludes `.env`** — that file holds the server's MySQL credentials and must never reach a phone.

---

## Configuration

`config.php` already prefers real environment variables over `.env`. The Android launcher
therefore configures the app exactly the way a production host does, and **no PHP file is
written on the device**:

| Variable | Value on Android | Effect |
|---|---|---|
| `DB_DRIVER` | `sqlite` | one local file instead of MySQL |
| `DB_PATH` | `filesDir/ledger.db` | app-private storage |
| `APP_TZ` | the device's zone | every date the app computes |
| `HL_LOCAL_TOKEN` | random per launch | loopback guard, below |
| `HL_SHARING` | `0` | invite/join routes return 404 |
| `HL_GOOGLE_SIGNIN` | `0` | no login screen; one local user |
| `HL_BACKUP` | `1` | draws the Drive panel in the drawer |
| `HL_APP_VERSION` | e.g. `1.0.5 (5)` | version line at the foot of the drawer |

`HL_SHARING` and `HL_GOOGLE_SIGNIN` are compiled in via `BuildConfig`, not read from a runtime
file or a remote switch. An app whose behaviour changes after review is the pattern that gets
it pulled from Play.

There was a second "connected" build flavour for an app talking to the hosted ledger. It was
deleted rather than tested, because it could not have worked: the bundled PHP is built
`--disable-all` with no OpenSSL, so it has no `https://` stream wrapper, and
`verifyGoogleIdToken()` fetches Google's tokeninfo endpoint over HTTPS. Enabling sign-in would
have produced a login screen that can never succeed, in a build still serving the local SQLite
file. A genuinely connected app is a WebView pointed at the website — different code, worth
writing when it is actually wanted.

---

## Five things that are easy to get wrong

### Never touch a socket on the main thread

`PhpServer.start()` waits for the interpreter by connecting to its port. Called from
`onCreate`, that connect throws `NetworkOnMainThreadException` — and a `runCatching` around
the probe swallows it, so the wait looks exactly like "not up yet" and runs until it times
out. The app crashed on launch with `php did not start listening`, while `php.log` showed the
server had been listening the whole time.

`startAsync()` exists for this: the interpreter starts on a worker thread and the WebView is
pointed at it from a callback on the main thread.

### The WebView needs a definite height, or every `vh` is zero

`pull.addView(web, ViewGroup.LayoutParams(MATCH_PARENT, MATCH_PARENT))` — the layout params are
load-bearing, not boilerplate. `SwipeRefreshLayout` inherits `ViewGroup`'s defaults, which are
`WRAP_CONTENT`, and a WebView whose height is `WRAP_CONTENT` is put into auto-sizing mode. In
that mode the viewport has no definite height and **every `vh` unit in the page computes to 0**,
while the page still paints at the right size. Nothing looks wrong until a length actually
depends on `vh`.

It cost a day. The themed dropdown's `max-height:min(52vh,320px)` resolved to `0px`, so its list
rendered as a 14-pixel sliver poking out between two fields — which reads exactly like a
stacking bug, and was chased as one. `min-height:100vh` was also doing nothing on the sign-in,
offline and terms pages. The tell is that `innerHeight` and `documentElement.clientHeight` are
both correct (920) while `getComputedStyle` on anything sized in `vh` returns `0px`.

Attach the WebView with remote debugging and probe it before theorising:

```bash
adb shell cat /proc/net/unix | grep -o 'webview_devtools_remote_[0-9]*'
adb forward tcp:9333 localabstract:webview_devtools_remote_<pid>
# then in DevTools, or over the protocol:
#   getComputedStyle(el).maxHeight   →  "0px" means the WebView is auto-sizing
```

`--preflight` fails if `addView(web…)` loses its `MATCH_PARENT`.

### Cleartext has to be allowed for 127.0.0.1

`usesCleartextTraffic="false"` blocks `http://127.0.0.1` too, and the WebView fails with
`ERR_CLEARTEXT_NOT_PERMITTED`. The fix is not to flip that flag globally — it is
`network_security_config.xml`, which keeps cleartext off everywhere and carves out loopback
only. Loopback never leaves the device; the Drive upload stays HTTPS-only.

### Loopback is not private

Any other app on the phone can open a socket to `127.0.0.1:<port>` and would be answered with
the household's entire ledger. So:

- the launcher generates a random token per process and passes it as `HL_LOCAL_TOKEN`
- it sets that token as a cookie on `http://127.0.0.1:<port>` **before the first page load**
- `index.php` rejects any request that cannot present it, before the session starts and before
  the database is opened

No other app can read this app's cookie jar, and the token is 24 random bytes.

### Never copy a live SQLite file

Copying `ledger.db` while the app is running captures a torn database plus a hot `-wal`, and it
restores as corruption. The backup path uses `VACUUM INTO`, which is one statement and always
produces a settled, consistent file:

```bash
php index.php --backup /path/to/snapshot.db
```

That mode refuses to overwrite an existing file and verifies `PRAGMA integrity_check` before
reporting success.

---

## The app lock

The ledger is one file on the phone with no account behind it, so the phone's own lock is the
only thing between it and whoever is holding the device. `MainActivity` asks for it once per
process, in the first `onStart` after creation — not on every return from Recents. It used to
re-arm in `onStop`, the way a payments app does, and that meant a prompt after every glance at
another app; while the app is in the background the phone's own lock screen stands guard, and a
fresh process starts locked again. Fingerprint or face, falling back to the PIN/pattern/password
— `BIOMETRIC_STRONG or DEVICE_CREDENTIAL` on API 30+, `setDeviceCredentialAllowed(true)` below
that, where the combined form throws.

Three details that are easy to get wrong:

- **Ask `BiometricManager.canAuthenticate()` first.** A phone with no lock set has nothing to
  check against; opening anyway is right, because refusing would leave the ledger unreachable
  rather than protected. Do not infer this from `onAuthenticationError` — the codes that mean
  "nothing enrolled" overlap with ones that mean an ordinary failed attempt, so treating them
  alike either locks the user out permanently or lets a failure through. The terms page says
  plainly what a phone with no lock means.
- **`onStart` must not prompt while the prompt is up.** Confirming a PIN on API 30+ is a separate
  system activity, so the activity stops and starts again mid-authentication; without the
  `prompting` guard a second prompt queues behind the one being answered.
- **The lock gates the view, not the data.** No key hangs off it. The database is protected by
  app-private storage, the same thing that protects it from other apps. If a stolen-and-rooted
  phone is in the threat model, the answer is a passphrase-derived key on the database itself.

Connecting a Drive account or answering Google's sign-in sheet leaves the app and comes back
without a prompt, because the process is the same one that was unlocked.

Testing it on an emulator, which ships with no lock at all:

```bash
adb shell locksettings set-pin 1234     # now the prompt appears on launch
adb shell input text 1234 && adb shell input keyevent 66
adb shell locksettings clear --old 1234 # back to the no-lock path
```

`adb exec-out screencap` renders the prompt as a black frame — it is a secure window. Check
`adb shell dumpsys window | grep mCurrentFocus` instead; it reads `Window{… BiometricPrompt}`.

---

## Google Drive backup

Use the **`drive.appdata` scope only**. `drive` and `drive.readonly` are Google *restricted*
scopes: shipping either means an annual CASA security assessment — real money, weeks of process.
`appdata` is not restricted, is invisible in the user's Drive UI, and can only see files this
app created.

One rolling `openledger-backup.db.gz` is kept, replaced on each run. Not a dated history:
keeping N copies of a financial database in someone else's cloud is a bigger promise than this
app should make, and Drive keeps its own revisions of a replaced file anyway.

### Setting up the OAuth client id

Backup stays switched off, cleanly, until `DriveAuth.WEB_CLIENT_ID` is filled in — the panel
says "not set up in this build" and nothing throws. To turn it on:

1. **Get the signing fingerprints you will register.** Debug first, so it works while developing:

   ```bash
   keytool -list -v -keystore ~/.android/debug.keystore \
           -alias androiddebugkey -storepass android -keypass android | grep SHA1
   ```

   And the release key you will actually ship with — for a Play App Signing upload, the SHA-1
   that matters is the **app signing certificate** Google shows under Play Console → Test and
   release → App integrity, not your upload key. Register both or Drive fails only in production.

2. **Google Cloud Console → new project** (or an existing one) **→ APIs & Services → Library →
   Google Drive API → Enable.**

3. **OAuth consent screen.** User type *External*. App name, support email, developer email.
   Under *Scopes → Add or remove scopes*, add `.../auth/drive.appdata` — it is listed as
   non-sensitive, so there is no verification queue and no CASA assessment. Do **not** add
   `drive` or `drive.readonly`; either one is restricted and costs an annual third-party
   security audit. While the app is in *Testing*, add your own Google account under
   *Test users* or sign-in returns `access_denied`.

4. **Credentials → Create credentials → OAuth client ID → Android.**

   - Package name: `com.xpertxyz.ledger` — must equal `applicationId` exactly.
   - SHA-1: from step 1. Create one entry per fingerprint (debug and release).

   You never paste this id anywhere. Google matches the app by package name plus signing
   fingerprint; the entry only has to exist.

5. **Credentials → Create credentials → OAuth client ID → Web application.** Name it anything;
   it needs no redirect URIs. Copy **this** client id.

6. Paste it into `DriveAuth.WEB_CLIENT_ID`:

   ```kotlin
   const val WEB_CLIENT_ID = "1234567890-abcdefg.apps.googleusercontent.com"
   ```

7. Rebuild, open the drawer, **Connect Google Drive**.

**The one mistake everyone makes:** putting the *Android* client id into `WEB_CLIENT_ID`. The
SDK wants the **web** one — the Android entry exists only so Google can recognise the caller.
Get it backwards and you get `APIException: 10 (DEVELOPER_ERROR)` with no further explanation.
Same error if the SHA-1 registered does not match the build you are running, which is why the
debug fingerprint has to be registered too.

The id is not a secret: it is a public identifier, and an attacker holding it still cannot
impersonate the app without the signing key. It is fine in the repository.

**When Drive works in debug and not from Play**, it is this and not something subtler: Play
re-signs the upload with its own app signing key, so the build on the tester's phone carries a
fingerprint that no `keytool` run against a local keystore will ever print. Ask the installed
build itself rather than guessing:

```bash
adb shell pm path com.xpertxyz.ledger          # → package:/data/app/.../base.apk
adb pull <that path> /tmp/installed.apk
$ANDROID_HOME/build-tools/*/apksigner verify --print-certs /tmp/installed.apk | grep SHA-1
```

`apksigner`, not `keytool -printcert -jarfile`: these APKs carry no v1 JAR signature, so keytool
answers "Not a signed jar file" and tells you nothing. Whatever that SHA-1 is has to be on an
Android OAuth client for `com.xpertxyz.ledger`; a client holds one fingerprint, so debug, upload
and Play app signing keys need one client each. The app now writes the reason into the backup
panel itself, so the phone names this rather than reloading in silence.

### Passphrase encryption

"We never see your data" is true — there is no server. But Google can read an unencrypted
backup, so the claim is only unconditional with a passphrase set. It is opt-in, from the same
panel, and off by default.

    "OLB1" | salt (16) | iv (12) | AES-GCM ciphertext+tag

PBKDF2-HMAC-SHA256, 210,000 iterations, 256-bit key. Compression happens **before** encryption —
ciphertext does not compress, so the other order would upload the full-size database.

Two decisions worth keeping:

- **The salt travels inside the blob**, not in local settings. The entire reason to hold a
  backup off-device is restoring onto a phone that has lost everything else, and that phone has
  no settings to read. Given the file and the passphrase, the key re-derives from nothing else.
  `BackupCryptoTest.saltTravelsInTheBlobSoAnotherDeviceCanOpenIt` is that scenario as a test.
- **The derived key lives in the Android Keystore, the passphrase is never stored.** A scheduled
  backup runs with nobody watching and cannot prompt, so the key has to persist; putting it in
  the Keystore keeps it out of app storage and usually inside hardware. The consequence is real
  and the UI says so before enabling: forget the passphrase and the Drive copy is gone. There is
  no recovery path because nobody else holds the key — that is the feature, not a gap.

GCM authenticates, so a wrong passphrase fails cleanly rather than producing a plausible-but-
wrong database, and the half-written plaintext is deleted.

Run the tests (they need a device — the Keystore has no JVM equivalent):

```bash
cd android && gradle connectedDebugAndroidTest
```

---

## Recurring items need no background job

`sweepRecurring()` runs on every authenticated request, and `MainActivity.onResume()` restarts
the server — so the first request after the app opens posts everything overdue. A phone that
was off for a month files that month on launch and then stops.

No cron, no WorkManager, no foreground service. This is the one place where Android is
*simpler* than the server deployment, which does need a cron job.

---

## Expenses from bank SMS

Every Indian bank, card and UPI provider sends a plain SMS for each debit. Switched on from the
drawer's **Bank SMS** panel, the app reads those on every open, keeps the debits, and offers
them on `/sms` as a ticked list — amount, day, an editable line of text prefilled with the
merchant the SMS names, and a category guessed from the household's own list — with one **Add**
button. Ticked rows go to `POST /sms/add`, which files each one through `createExpense()`, the
same function as the Add tab and the watch — or, for a row filed under an investment type,
through `createInvestment()`, the Invest form's.

It works on both ledgers without a second implementation: the page and the drawer panel are
views.php, served by whichever ledger is on, and `window.HLSms` is injected into the WebView
either way. Online mode needs the website deployed with this views.php, nothing more.

```
 onResume ─► SmsBridge.scanIfEnabled()          (IO thread)
              │  content://sms/inbox, date > cursor
              │  SmsParser.parse()  → amount, debit/credit, merchant, account, ref, date, kind
              │  debits → files/sms-pending.json ; cursor = newest date read
              ▼
         found any? ──► web.loadUrl(origin + "/sms")
                                │  HLSms.pending(categories) → rows + SmsCategorizer's guess
                                │  Add N ──► POST /sms/add ──► createExpense() / createInvestment()
                                └─ HLSms.done(added, skipped): learn merchant → category, drop rows
```

Things that are decided, and why:

- **Read once.** The cursor is the arrival time of the newest SMS processed; a scan reads
  `date > cursor` and nothing else. Rows wait in the file until added or skipped, so closing the
  app mid-review loses nothing and re-reads nothing. The first scan looks back **seven days**;
  after that, only forward. Turning the feature off keeps the cursor, so off-and-on again
  re-offers nothing; turning it on months later pulls a stale cursor forward to a week back
  rather than replaying the gap. A phone merely left unopened for ten days reads all ten.
- **Untick is a decision.** Add files the ticked rows and skips the rest in the same breath;
  a row that stayed behind would otherwise be offered on every open until it was dealt with.
  While rows wait, every page shows a pill — *3 debits from SMS · Review*.
- **The parser is regexes with a corpus, not a model.** `SmsParser.kt` is pure Kotlin, and
  `SmsParserTest.kt` holds one message per bank template it reads (HDFC, SBI, ICICI, Axis,
  Kotak, PNB, BoB, IDFC, Yes, IndusInd, Federal, SBI Card, Amex …) and one per thing it must
  refuse: OTPs that quote the amount they protect, bills that are due, autopay warnings for next
  week, requests, failures, balances, promotions, and anything from a phone number or a `-P`
  header. Add the message to the test first, then the phrase to the regex. What the parser
  cannot know — which household category `q1234567@ybl` is — no small model knows either, so
  it is learned instead: every Add records merchant → category, and that wins next time.
  `gradle :app:testDebugUnitTest` runs both in seconds, no device needed.
- **A card bill paid from the account is offered unticked** and tagged *card bill*. The card's
  own spends are already in the list, so adding the bill as well counts the month twice — the
  README's rule that a bill is one ordinary expense still holds for households whose card sends
  no per-swipe alert; they tick it.
- **A debit can be an investment.** A mutual fund bought once, a stock, a deposit: the money
  leaves the account exactly like a spend. The picker lists the household's active investment
  types under an *Investments* heading after the categories, and the text becomes the
  investment's name (required, 80 characters) instead of the expense's note. The bridge was
  not changed for this: the page hands it the types after the categories, with negative ids,
  and `SmsCategorizer`'s existing investment bucket (Groww, Zerodha, BSE, ICCL, CAMS, "mutual
  fund" …) finds them by the same synonyms it uses for categories. A type named like a
  category ("Other") goes over as "Other (inv)" so the bridge's name→id map cannot confuse the
  two — never "(investment)", which the investment synonyms would match first.
  `SmsCategorizerTest.investmentTypesAfterTheCategories` holds that contract.
- **Every bridge method but `status()` refuses a page that is not ours.** A JavascriptInterface
  is handed to every page the WebView loads, and online mode includes Google's sign-in. The
  guard reads a URL kept by `onPageStarted`, because `WebView.getUrl()` may not be called from
  the bridge's thread. `--preflight` checks the guard is still on every method.
- **Nothing leaves the phone on its own.** The inbox is read natively; the page gets parsed rows
  and enough of the text to recognise them; what the household ticks is posted to the ledger
  it is looking at and nowhere else.

### Play policy

`READ_SMS` is a restricted permission. Play's SMS and Call Log policy permits it for personal
finance apps that turn transaction messages into expense records, which is exactly this — but
it is granted through the **Permissions Declaration Form** in Play Console at the next release.
Core functionality: **SMS based money management**, that one alone. Point the reviewer at the
drawer panel and `/sms`. Three things the review checks:

- **Prominent disclosure before the prompt.** The drawer panel is it: it names the data (the
  bank's SMS), what it is for, that it stays on the phone, and the permission is only asked
  for on the button under that text. Do not move the request anywhere earlier.
- **The privacy policy names it.** The listing's policy URL has to say the app reads bank SMS
  on the device to suggest expenses and sends none of it anywhere.
- **Data safety.** Play counts data as *collected* only when it leaves the device. The SMS
  text never does, so it is not declared; the expense rows the user ticks are their own ledger
  entries, already covered by what the form says about the ledger.

### Trying it on the emulator

The emulator console delivers real SMS into the inbox, so the whole path runs without a SIM:

```bash
adb emu sms send VM-HDFCBK "Sent Rs.500.00 From HDFC Bank A/C x1234 To SWIGGY On 15/09/26 Ref 123456789012"
adb shell pm grant com.xpertxyz.ledger android.permission.READ_SMS   # or answer the prompt
```

Open the drawer, **Read my bank SMS**, and `/sms` opens with the row. A debug build exposes the
WebView over `webview_devtools_remote_<pid>`; `Runtime.evaluate` of `HLSms.status()` from there
is the quickest way to see the cursor, the count waiting and how many credits were left alone.

## Updates ship through Play

The app does **not** fetch code from git at runtime. That was considered and rejected:

- it is a channel for running new code on a device holding a household's finances, which
  contradicts the entire privacy claim
- Play's Device and Network Abuse policy treats downloaded behaviour-changing code as a
  violation; the interpreter carve-out makes it survivable, but it is a gray zone
- a `git pull` on-device means shipping a git client, where a signed release tarball would be
  a tenth of the code

If release friction ever justifies over-the-air updates, do it properly: signed bundles, an
Ed25519 public key pinned in the APK, signature verified before extraction, monotonic version
numbers, atomic swap, and rollback on failed boot.

`PhpServer.syncAppCode()` re-copies the PHP out of assets whenever `versionCode` changes, so an
app update always brings its code with it.

### The in-app update bar

`UpdateBridge` (`AppUpdate.kt`) drives Play's **flexible** update flow. Not the immediate one:
that is a full-screen Google-blue sheet that cannot be themed and blocks the ledger until it
finishes. Flexible downloads in the background and leaves the UI to us: the offer, the progress
bar and the restart prompt are one native strip `MainActivity` draws over the WebView, in the
colours the page hands it (`HLTheme.paint` for the background, `HLTheme.accent` for the accent).

It used to be drawn by `layout()` in views.php. That made it a feature of one page template: it
was absent on the sign-in page, on the terms, on any error page, and in online mode until the
website had been deployed with the same views.php as the app. Drawn by the shell, it is there
on every screen the WebView can show, in either mode. The one screen Google keeps is the single
dialog asking permission to download, which is not ours to skip.

The bridge reports through its `onChange` callback, which `MainActivity.renderUpdate()` answers
on the main thread; an empty `state` hides the strip, so a debug build never sees it.
`refresh()` runs on every `onResume`, because a download that finished while the app was in the
background sends no callback to a process that was not listening.

"Later" is deliberately session-only: the offer comes back the next time the app is opened,
rather than never.

**It cannot be tested from a debug build.** Play answers `appUpdateInfo` only for an app it
installed itself, with a higher `versionCode` live on a track the tester is on. From anything
else the check fails, the state stays empty, and nothing is drawn — which is the correct
behaviour, not a bug. To see it: install from internal testing, then upload a build with a
higher `versionCode` and wait for Play to notice.

---

## Offline, in online mode

Local mode is never offline: the ledger is a file and the server is in-process. Everything
below is about online mode, where the WebView is showing the website — and most of it is the
website's, so the browser gets it too.

- **Page-load bar.** A browser draws a thin bar under the status bar while a page is on its
  way; a WebView has no chrome and drew nothing, so a slow page read as a dead tap.
  `WebChromeClient.onProgressChanged` drives a 3dp `ProgressBar` over the top of the shell, in
  the palette's accent.
- **The site keeps copies of itself.** `sw.js`, registered by `themeBootScript()` over https
  only, keeps every page it has served and every static asset, and answers from them when the
  network is gone. Pages are network-first — a page is per-user and is never served stale while
  the network is up — and the copies are wiped whenever `/login` is reached, so nothing kept for
  one account is shown to the next. For a page it holds no copy of it answers `/offline`, a
  public route index.php serves ahead of the sign-in gate so the worker can fetch it at install.
- **Before the worker exists** — the first launch, or a phone that has never reached the
  site — Chrome's grey error page is replaced by `MainActivity.offlineHtml()`: the same screen,
  in the last colours the page handed over, with a Try again link. Both pages reload themselves
  on the `online` event, so nothing has to be tapped.
- **Entries saved offline.** The submit handler in `layout()` posts every form through
  `fetch()`. When the POST cannot leave the phone and the route is one of the ledger's own
  tables, the form's fields are kept in `localStorage` (`ol-queue`) and replayed in order on the
  next `online` event and on every page load until they are gone; the CSRF token is swapped for
  the current page's at replay. Sign-in, invites, pairing and ledger switching are never queued.
  The pill at the top says what is waiting, and the page reloads once the queue drains.

Nothing native listens for connectivity. The WebView raises `online` / `offline` in the page,
which is where every reaction lives, and `navigator.onLine` is what the pill reads.

## Two ledgers, and the one-way bridge between them

The phone can hold two SQLite files and they are deliberately unrelated:

| File | What it is |
|---|---|
| `files/ledger.db` | the ledger this phone owns. The only one Drive ever backs up. |
| `files/online.db` | a snapshot of whichever online ledger is being viewed. Never backed up. |

The snapshot is refreshed while online: on every resume, whenever a page of the site finishes
loading (which is the first moment after signing in that there is a session to fetch with), and
whenever the page reports a save through `HLSync.refresh()`. All three go through one debounce,
so a burst of saves is one download.

The website builds it. `/export/ledger.db` streams the active household as a SQLite file, and
`buildLocalLedgerExport()` in lib.php **flattens the identity on the way out**, which is the
whole reason it is a function rather than a `VACUUM INTO`:

- exactly one user comes out, carrying `google_sub = 'local-device-user'`, owning the ledger
- spender labels keep their names but only that user stays linked to a login
- invites and device tokens, which are live server-side credentials, are left behind

Skip that and nothing appears broken until you look: the local build finds its user by that
sub and the watch's CLI takes the first user by id, so an unflattened copy makes the app decide
it is a first run and build a *second* household beside the imported one, with every entry
invisible. `--preflight` builds a real export and checks all of it.

The drawer's "Put this copy on the phone" hands the snapshot to `--restore`, which validates it,
keeps the ledger it replaces at `ledger.db.pre-restore`, then the app switches to local mode and
restarts. It refuses while the offline queue still holds entries, because those exist only in
the browser and the server-built snapshot cannot contain them.

One direction only. Nothing here ever pushes this phone's entries up: that would be a merge
into a ledger other people are writing to, not a copy.

The download is Kotlin rather than PHP for the reason given above — the bundled interpreter has
no OpenSSL and so no `https://` wrapper.

### Testing it without the production site

`AppMode.SITE` is compiled in, so point it at `http://127.0.0.1:8090` for a throwaway debug
build and use `adb reverse tcp:8090 tcp:8090`. Loopback is the one host the network security
config already permits in cleartext, so nothing else needs relaxing. Run the site with
`APP_DEBUG=1` and its dev-stub sign-in works inside the WebView. Revert the constant afterwards.

## Schema upgrades

The MySQL migration ladder in `lib.php` does not run on SQLite. Instead `sqliteSync()` makes the
database match `SCHEMA_STATEMENTS` declaratively: it creates missing tables, adds missing
columns, and creates missing indexes on every boot. A fresh install and an upgraded one converge
on the same shape, and a future schema change needs no new migration entry for Android.

Its one limit, marked in the code: it only *adds*. SQLite cannot drop or retype a column
without a table rebuild, and nothing in this app's history has needed to.

---

## iOS

This architecture does not port. iOS forbids `fork`/`exec`, so there is no way to spawn a PHP
process, and downloaded interpreted code is not permitted either. A future iOS app would have
to link PHP as a library and drive it in-process. Nothing in the PHP layer assumes a subprocess,
so that door is still open — but it is a different app, not a recompile.

---

## Releasing to Play

Gradle Play Publisher (`com.github.triplet.play`, 4.x — the line that supports AGP 9) uploads
the phone and the watch from the command line. Both modules apply it; two tasks in
`android/build.gradle.kts` drive the pair, and the plugin commits both into **one** Play edit,
because they share an applicationId.

```bash
cd android
./gradlew publishInternal      # build, sign and upload both bundles to internal testing
./gradlew publishProduction    # promote what is on internal testing to production — no rebuild
```

Production is a promotion on purpose: what reaches users is the exact binary that was tested.

**One-time setup**

1. A Google Cloud service account with the *Google Play Android Developer API* enabled, its
   JSON key downloaded, and its email invited in Play Console → *Users and permissions* with
   release rights for this app.
2. Wear OS added under Play Console → *Advanced settings → Form factors*. That is what creates
   the `wear:` tracks the watch module publishes to.
3. Secrets in `~/.gradle/gradle.properties` — outside this repository, which is public. The
   upload key is the one Android Studio's signing wizard has been using:

   ```properties
   olPlayCredentials=/Users/you/keys/openledger-play.json
   olUploadStoreFile=/Users/you/keys/openledger-upload.jks
   olUploadStorePassword=…
   olUploadKeyAlias=upload
   olUploadKeyPassword=…
   ```

   On CI, pass the same names as `ORG_GRADLE_PROJECT_olUploadStorePassword` and so on, and
   the key's JSON in `ANDROID_PUBLISHER_CREDENTIALS` instead of `olPlayCredentials`.

**Every release**

1. Bump `versionCode` / `versionName` in `app/build.gradle.kts` — and in `wear/`, if the
   watch changed. Play refuses a version code it has seen. Never switch the plugin to its
   `AUTO` strategy: it would renumber the phone into the watch's 10001+ range.
2. `./build-php.sh` once per machine. A release build refuses to start without `libphp.so`,
   because an app without it installs cleanly and fails on every page.
3. `./gradlew publishInternal`, test it from the internal-testing link, then
   `./gradlew publishProduction`.

Things worth knowing:

- **A watch whose versionCode did not change is skipped**, with a warning, so a phone-only
  release is still one command. When the watch was skipped, promote the phone alone:
  `./gradlew :app:promoteReleaseArtifact`.
- **Wear's internal track name is not settled.** Google's track docs say `wear:qa`; the API
  has been reported to answer `wear:internal`, which is the default here. If Play says the
  track does not exist, add `-PolWearInternalTrack=wear:qa`.
- **Staged rollout** instead of 100%:
  `./gradlew :app:promoteReleaseArtifact --release-status inProgress --user-fraction .2`.
- **READ_SMS** needs its Permissions Declaration filed in Play Console (see *Expenses from
  bank SMS* above) before Play will roll out a release that carries it.

## Play Store checklist

- Data Safety declaration must match the privacy claim exactly. Declare the Drive backup as a
  user-initiated transfer to the user's own account. A mismatch is a rejection.
- Account deletion URL, for the same form: `https://ledger.xpertxyz.com/account/delete`. Signed
  out it explains and offers sign-in; signed in it is the page behind the drawer's "Delete my
  account". Deletion is immediate and total — `deleteAccount()` in lib.php, held by
  `--preflight` to every table that carries a household_id — and nothing is retained.
- `allowBackup="false"` and the exclusions in `data_extraction_rules.xml` keep the ledger out
  of Google's automatic cloud backup and device-to-device transfer.
- arm64 only. Every current device is arm64, and each extra ABI adds another ~12 MB.
