# CLAUDE.md

This file provides guidance to Claude Code (claude.ai/code) when working with code in this repository.

## What this repo is

**Open Ledger**, an open-source (MIT) household ledger: expenses, earnings, investments,
recurring items, investment goals, and a ledger shared with family. Plain PHP — no framework,
no build step, no package manager, no dependencies. One codebase ships three ways:

- **Website**: PHP + MySQL on shared hosting, Google One Tap sign-in. `.htaccess` routes every
  request through `index.php`; `router.php` does the same for `php -S` locally.
- **Android app** (`android/app`): the same PHP files are copied into the APK, served by a
  bundled PHP interpreter over loopback to a WebView, against a SQLite file. See `ANDROID.md`.
- **Wear OS app** (`android/wear`): native Kotlin, a client of the website's `/api/*` or of the
  phone app over the Data Layer. See `WEAR.md`.

| File | Role |
|---|---|
| `index.php` | CLI modes (`--selfcheck`, `--preflight`, `--cron`, `--backup`, `--restore`, `--wear-*`), then the request flow: POST handlers in one `switch`, GET pages in another. |
| `lib.php` | Schema + migrations, DB bootstrap, dialect helpers, auth/CSRF/rate limit, permissions, recurring sweep. |
| `views.php` | All rendering (`render*()`), themes, the inline `SVG_SPRITE` the app draws icons from. |
| `goals.php` | Investment goals. `goalProject()` is pure and asserted in `goalsSelfcheck()`. |
| `api.php` | The watch's bearer-token API. |

`README.md` covers features, architecture and the behaviours worth knowing; `docs/DESIGN.md` is
the original handoff brief, `docs/DEPLOY.md` the deploy checklist, `docs/plans/` designs not yet
built. `Home Expense Tracker.dc.html` is the original prototype in a design-tool format that only
renders inside that tool — read it as a spec, never edit it.

**Adding a PHP file that `index.php` requires means adding it to `phpAppFiles` in
`android/app/build.gradle.kts`**, or every page on the phone answers 500. `--preflight` checks this.

Run it locally: `DB_DRIVER=sqlite DB_PATH=/tmp/demo.db php tests/demo-seed.php`, then the same
env with `php -S 127.0.0.1:8152 router.php`. `--preflight` also runs `--selfcheck` with
assertions on. Android unit tests: `cd android && ./gradlew test`.

## Non-obvious behavior rules

Two rules in docs/DESIGN.md are easy to miss and will be gotten wrong by default:

1. **Recurring → expense auto-posting.** A recurring item does *not* create an expense when created/edited. It only posts once `next_date` has actually passed, then loops forward through any missed periods. `sweepRecurring()` does this from the daily `--cron`, and opportunistically on authed requests (on Android, the first request after launch) — never from a client tick.
2. **Credit-card bills are ordinary expenses.** No separate statement-import entity; the household logs the bill as one expense on the day it's paid. Don't invent a statement-reconciliation feature.

Also: Save buttons must be **disabled** until valid (amount > 0, non-empty names) — not just no-op. Every list row deletes immediately on trash click (no confirm) in the prototype; adding a confirm dialog for destructive actions is acceptable.

## Writing SQL: this app runs on two databases

The same PHP serves the website on **MySQL** and the Android app on **SQLite** (see `ANDROID.md`).
One codebase, two dialects — so every new query has to work on both.

- **Never ask the database for the time.** No `NOW()`, `CURDATE()`, `UNIX_TIMESTAMP()`. Compute
  in PHP with `today()` / `nowSql()` / `time()` and bind it as a parameter. This is also what
  keeps dates in `APP_TZ` instead of whichever timezone the server happens to run in.
- **Extract date parts through the helpers** in `lib.php`: `sqlYm()`, `sqlYear()`, `sqlMonth()`,
  `sqlDay()`, `sqlCharLen()`. Never write `DATE_FORMAT`, `MONTH()`, `DAY()`, `CHAR_LENGTH` directly.
- **No `HAVING` without a `GROUP BY`.** MySQL allows it as a filter on a computed alias; SQLite
  rejects it. Wrap the query and use an outer `WHERE`.
- **`ON DUPLICATE KEY UPDATE` needs a SQLite branch** (`ON CONFLICT ... DO UPDATE`, `excluded.`
  instead of `VALUES()`, `CASE WHEN` instead of `IF()`). There is exactly one upsert in the app,
  in `rateLimit()`; check `isSqlite($db)` if you add another.
- **`SCHEMA_STATEMENTS` stays written in MySQL.** `sqliteSchema()` translates it — don't keep a
  second copy. `MIGRATIONS` is MySQL-legacy only; SQLite reconciles declaratively in
  `sqliteSync()`, so a schema change needs no new migration entry for Android.
- Money is exact `DECIMAL` on MySQL and float `NUMERIC` on SQLite. Aggregates go through
  `roundMoney()`.

Verify both before shipping: `php index.php --preflight` and
`DB_DRIVER=sqlite DB_PATH=/tmp/t.db php index.php --preflight`, then
`php tests/dual-driver.php` under each driver — the two reports must be byte-identical.

## Editing the design tokens

The app links `design-tokens/styles.css` verbatim and consumes `var(--color-*)`, `var(--font-*)`, `var(--space-*)`, `var(--radius-*)`, `var(--shadow-*)` — never hard-code those values. This is a hard rule from `design-tokens/organic-design-system-guide.md`.

If asked to change the look, edit the `:root` variables at the top of `design-tokens/styles.css` — the tonal ramps (`--color-accent-100..900`, `--color-accent-2-100..900`, `--color-neutral-100..900`) are generated in OKLCH on one shared lightness scale, so preserve that relationship when adjusting: don't tweak a single step in isolation.
