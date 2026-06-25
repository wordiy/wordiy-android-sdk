# Wordiy Demo App — Plan (Android + iOS, unified)

## Goal

Show the SDK's value and API through **progressive complexity**, with one overriding message:

> **Almost no code to integrate.** Add ~2 lines (configure + wrap) to an existing app, and your
> existing `getString` / XML / `getString(id, arg)` call sites start showing over-the-air
> translations with **no other changes**.

Most adopters have large apps with lots of logic — the less they must touch, the better. So the demo
leads with **zero-touch** integration, then shows the **advanced `Wordiy.t()` API** as an opt-in for
teams that want dynamic/dashboard-driven keys.

This is also the **Phase 10 verification gate**: the on-device proof of things unit/Robolectric tests
can't cover (real OTA round-trip, AppCompat factory delegation, offline, live RTL switch).

> **Status (2026-06-24): Tier 1 DONE and validated on emulator** — cold start, en⇄ar switch (RTL),
> and cold restart all serve OTA. A real AppCompat bug was found and fixed (the delegate's
> `createConfigurationContext` dropped our `WordiyResources`; the wrapper now re-wraps it). The
> placeholder format is now settled: **printf with explicit indices (`%1$s`/`%1$d`) for variables, CLDR category-map for plurals —
> no ICU** (matches the Android exports of both Lokalise and Tolgee). Tiers 2–3 below reflect that.

## Integration footprint (the entire thing the demo shows you add)

```kotlin
// 1) Application.onCreate
Wordiy.configure(this, WordiyConfig(apiKey = BuildConfig.WORDIY_KEY, currentVersion = "1.0.0"))

// 2) BaseActivity
override fun attachBaseContext(base: Context) = super.attachBaseContext(Wordiy.wrap(base))

// 3) (optional) refresh already-visible screens after an update / language switch
lifecycleScope.launch { Wordiy.changes.collect { Wordiy.retranslate(this@BaseActivity) } }
```

That's it. Everything below "just works" on top of those lines.

## Progressive complexity (what the single screen shows, top to bottom)

**Tier 1 — zero-touch, no call-site changes (the hero):**
- `home_title` — plain string in XML: `android:text="@string/home_title"`
- `home_subtitle` — plain string in code: `getString(R.string.home_subtitle)`
- `home_greeting` — **variable**, native Android: `getString(R.string.home_greeting, userName)`
  (baseline `strings.xml` and the OTA value both use printf `%1$s` — identical `String.format`, zero conversion)
- `home_cta` — a Button label via XML

**Tier 2 — advanced, opt-in `Wordiy.t()` (one labeled example + a code comment):**
- The same greeting rendered programmatically: `Wordiy.t("home_greeting", userName)` (positional args,
  same printf value) shown under an "Advanced API" label, to demonstrate the key-first option (useful
  for dynamic keys, non-resource strings, or pure-logic layers). A code comment explains when to reach for it.

**Tier 3 — plurals (deferred):** `cart_item_count` via `getQuantityString(R.plurals.cart_item_count, n, n)`
— wired in the layout/code but inactive until the backend exports plural **category maps**. Clearly marked
"coming when the backend plural export lands."

**Controls (prove the OTA + locale behavior):**
- "Check for updates" button → `lifecycleScope.launch { Wordiy.checkForUpdates() }`, with a status line
  bound to `Wordiy.updateStatus` (Checking → Installed(v) / UpToDate / Failed) — proves typed status,
  never a crash.
- Language toggle **English / العربية** → `Wordiy.setLocale("ar"/"en", persist = true)` then
  `retranslate()` — instant, offline, RTL.
- Offline: documented as "enable airplane mode and relaunch — cached translations still show."

**Making the OTA override visible:** baseline `strings.xml` values are tagged, e.g.
`home_title = "Welcome (built-in)"`; the OTA bundle ships `"Welcome to Wordiy"`. So the text visibly
flips after "Check for updates" — clear proof the OTA value won.

## Keys (unified across Android + iOS)

All keys are defined in `strings.xml` (baseline/fallback) **and** published in the OTA bundle. Names
are meaningful, scoped, and valid Android resource names (underscores; no hyphens):

- `home_title` (plain)
- `home_subtitle` (plain)
- `home_greeting` (variable: printf `%1$s` in both baseline and OTA)
- `home_cta` (button)
- `cart_item_count` (plural: OTA category map `{"one":"%1$d item","other":"%1$d items"}`, deferred)

## Tier 1 — concrete values (baseline vs OTA)

Baseline `strings.xml` values are intentionally different from the OTA values so the developer SEES
the text change after "Check for updates" — visible proof the SDK works.

English:

| Key | strings.xml (baseline) | OTA bundle (en.json) |
|---|---|---|
| home_title | Welcome (built-in) | Welcome to Wordiy |
| home_subtitle | Local subtitle from strings.xml | Translations delivered over the air |
| home_greeting | Hi %1$s (built-in) | Hello, %1$s! Welcome back |
| home_cta | Continue (built-in) | Get started |

Arabic:

| Key | values-ar/strings.xml (baseline) | OTA bundle (ar.json) |
|---|---|---|
| home_title | مرحبًا (مدمج) | أهلاً بك في وردي |
| home_subtitle | نص فرعي محلي | ترجمات تصل عبر الهواء |
| home_greeting | أهلاً %1$s (مدمج) | مرحبًا %1$s! يسعدنا عودتك |
| home_cta | متابعة (مدمج) | ابدأ الآن |

The variable uses printf with explicit positional indices (`%1$s`) in both baseline and OTA; the SDK
formats via `String.format`, identical to native `getString(R.string.home_greeting, name)` — no conversion.

OTA bundle files to publish (project behind the demo Api-Key):

en.json
```json
{ "home_title": "Welcome to Wordiy", "home_subtitle": "Translations delivered over the air", "home_greeting": "Hello, %1$s! Welcome back", "home_cta": "Get started" }
```
ar.json
```json
{ "home_title": "أهلاً بك في وردي", "home_subtitle": "ترجمات تصل عبر الهواء", "home_greeting": "مرحبًا %1$s! يسعدنا عودتك", "home_cta": "ابدأ الآن" }
```

When plurals (Tier 3) land, `cart_item_count` is a **category-map object** per locale, e.g.
en: `"cart_item_count": {"one":"%1$d item","other":"%1$d items"}`;
ar: `"cart_item_count": {"zero":"…","one":"…","two":"…","few":"…","many":"…","other":"…"}`.

(`app_name` is baseline-only — the launcher label, not OTA-overridable.)

## App stack & shape

- **Single Activity, AppCompat + XML.** AppCompat specifically exercises the `Factory2`/AppCompat
  delegation path that Robolectric couldn't validate — the one real gap to confirm on device.
- One screen with the tiered labels + controls above. Compact, demonstrates every goal at once.
- Optional: a couple of **Espresso** tests asserting OTA strings appear after `checkForUpdates`
  (regression value) — nice-to-have, not required for v1.

## Config

- `WORDIY_KEY` (the read-only Content Delivery `Api-Key`, embed-safe) supplied via
  `local.properties` → `BuildConfig` (models good practice; not committed).
- `currentVersion = "1.0.0"` — intentionally below the published bundle version so the server reports
  an update on first check.
- `environment = PRODUCTION` (content channel). Host stays the internal staging URL.

## Backend dependencies (must be ready for a real round-trip)

1. **Re-publish the staging bundle** for the project behind the demo Api-Key with the unified key set
   above, in `en` and `ar`.
2. **Android export format (no ICU):** variables as printf with explicit positional indices (`%1$s`, `%1$d`); plurals as a
   CLDR **category-map object** per key (`{"one":"%1$d item","other":"%1$d items"}`, full
   `zero/one/two/few/many/other` set where the locale needs it). Plain strings unchanged. Flat
   per-locale JSON, one file per locale, no `type` field. (This is the consolidated backend ticket.)
3. Plurals can be added to the demo once that export is live.

## iOS unification (key names only — iOS is a separate SDK + exporter)

iOS is a **decoupled** SDK with its **own exporter and bundle format** — it does NOT share the Android
printf bundle. Unification here means **matching key names and demo scenarios**, not the wire format.
The iOS demo currently uses flat keys (`welcome`, `intro`, `with-var`, `items-count`) — and `with-var`
isn't even a valid Android resource name. To align:
- Rename iOS demo keys to the set above (`home_title`, `home_subtitle`, `home_greeting`,
  `cart_item_count`) so both demos show the same scenarios and structure per platform.
- Each platform publishes its own bundle in its own format; only the key names and the on-screen story
  are shared.

## Verification checklist (Phase 10 exit)

- [x] First launch: "(built-in)" strings → after "Check for updates", OTA values replace them.
- [x] `android:text="@string/…"` and `getString(R.string.…)` both show OTA values (AppCompat path).
- [x] Cold restart serves the cached OTA bundle (offline) and persists the selected locale.
- [x] EN ⇄ ع switch flips the UI instantly, RTL correct, no refetch.
- [ ] Variable string renders with the runtime arg (zero-touch `getString(id, arg)`) — Tier 2.
- [ ] `Wordiy.t("home_greeting", userName)` renders (advanced, positional) — Tier 2.
- [ ] Airplane mode + relaunch → cached translations still shown (offline) — explicit test.
- [ ] Forced failure (bad key / no network) → `UpdateStatus.Failed`, no crash.
- [ ] (later) Plural renders correct CLDR category once the backend category-map export is live.
