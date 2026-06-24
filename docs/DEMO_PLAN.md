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
  (baseline `strings.xml` uses `%1$s`; the OTA value uses ICU `{0}` — both render "Hello, Sami!")
- `home_cta` — a Button label via XML

**Tier 2 — advanced, opt-in `Wordiy.t()` (one labeled example + a code comment):**
- The same greeting rendered programmatically: `Wordiy.t("home_greeting", "name" to userName)`
  shown under an "Advanced API" label, to demonstrate the key-first option (useful for dynamic keys,
  non-resource strings, or pure-logic layers). A code comment explains when you'd reach for it.

**Tier 3 — plurals (deferred):** `cart_item_count` via `getQuantityString(R.plurals.cart_item_count, n)`
— wired in the layout/code but inactive until the backend exports `{count}` plurals. Clearly marked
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
- `home_greeting` (variable: baseline `%1$s`, OTA `{0}`)
- `home_cta` (button)
- `cart_item_count` (plural: OTA `{count, plural, one {{count} item} other {{count} items}}`, deferred)

## Tier 1 — concrete values (baseline vs OTA)

Baseline `strings.xml` values are intentionally different from the OTA values so the developer SEES
the text change after "Check for updates" — visible proof the SDK works.

English:

| Key | strings.xml (baseline) | OTA bundle (en.json) |
|---|---|---|
| home_title | Welcome (built-in) | Welcome to Wordiy |
| home_subtitle | Local subtitle from strings.xml | Translations delivered over the air |
| home_greeting | Hi %1$s (built-in) | Hello, {0}! Welcome back |
| home_cta | Continue (built-in) | Get started |

Arabic:

| Key | values-ar/strings.xml (baseline) | OTA bundle (ar.json) |
|---|---|---|
| home_title | مرحبًا (مدمج) | أهلاً بك في وردي |
| home_subtitle | نص فرعي محلي | ترجمات تصل عبر الهواء |
| home_greeting | أهلاً %1$s (مدمج) | مرحبًا {0}! يسعدنا عودتك |
| home_cta | متابعة (مدمج) | ابدأ الآن |

The variable syntax differs by source on purpose: baseline uses Android `%1$s`; OTA uses ICU `{0}`.
Both render via `getString(R.string.home_greeting, name)`.

OTA bundle files to publish (project behind the demo Api-Key):

en.json
```json
{ "home_title": "Welcome to Wordiy", "home_subtitle": "Translations delivered over the air", "home_greeting": "Hello, {0}! Welcome back", "home_cta": "Get started" }
```
ar.json
```json
{ "home_title": "أهلاً بك في وردي", "home_subtitle": "ترجمات تصل عبر الهواء", "home_greeting": "مرحبًا {0}! يسعدنا عودتك", "home_cta": "ابدأ الآن" }
```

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
2. Parameterized strings exported with **numbered** ICU placeholders (`{0}`), plurals with
   `{count, plural, …}` using `{count}` (the two known exporter fixes).
3. Plurals can be added to the demo once that export is live.

## iOS unification (fix the iOS demo to match)

The iOS demo currently uses flat keys (`welcome`, `intro`, `with-var`, `items-count`) — and `with-var`
isn't even a valid Android resource name. To unify:
- Rename iOS demo keys to the set above (`home_title`, `home_subtitle`, `home_greeting`,
  `cart_item_count`) in its `.strings`/`.stringsdict` and code.
- Use the same published bundle → both demos show identical content and structure, demonstrating the
  same scenarios per platform.

## Verification checklist (Phase 10 exit)

- [ ] First launch: "(built-in)" strings → after "Check for updates", OTA values replace them.
- [ ] `android:text="@string/…"` and `getString(R.string.…)` both show OTA values (AppCompat path).
- [ ] Variable string renders with the runtime arg (zero-touch `getString(id, arg)`).
- [ ] `Wordiy.t("home_greeting", "name" to …)` renders (advanced path).
- [ ] Airplane mode + relaunch → cached translations still shown (offline).
- [ ] EN ⇄ ع switch flips the UI instantly, RTL correct, no refetch.
- [ ] Forced failure (bad key / no network) → `UpdateStatus.Failed`, no crash.
- [ ] (later) Plural renders correct CLDR category once backend `{count}` export is live.
