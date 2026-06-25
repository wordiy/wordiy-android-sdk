# Android OTA bundle: placeholders (variable interpolation)

* Proposal: WOTA-0001
* Authors: Wordiy Mobile SDK team
* Review Manager: TBD
* Status: **Awaiting backend implementation** (SDK side implemented)
* Implementation (SDK): `wordiy-android-sdk` — `wordiy-core/.../internal/translations/TranslationRepository.kt`, `wordiy-core/.../internal/Args.kt`, `wordiy-views/.../WordiyResources.kt`
* Related: [WOTA-0002 — Android OTA bundle: plurals](0002-android-ota-plurals.md); BACKEND-001 — canonical key naming (separate backend ticket, in the research workspace)
* Supersedes: the placeholder portion of `tickets/BACKEND-002-bundle-format.md`

## Summary of changes

This spec defines how **variable placeholders** are represented in the Wordiy **Android** over‑the‑air (OTA) translation bundle.

The Android OTA bundle is a **flat, per‑locale JSON file** (`en.json`, `ar.json`, …), each a map of `key → value`. A value is either a string (covered here) or an object (a plural — see [WOTA-0002](0002-android-ota-plurals.md)).

For string values, placeholders are **printf‑style with explicit positional indices** — `%1$s`, `%2$s`, `%1$d`, … There are **no named placeholders** (`{name}`) and **no ICU MessageFormat** (`{0}`, `{0, plural, …}`) on Android. (Bare `%s`/`%d` are valid printf and the SDK accepts them defensively, but the exporter **always emits explicit indices** — see §3.) This is a normalized form of the printf that Lokalise and Tolgee also export, aligned with Android's native string‑resource model.

This is a **backend export‑format** spec. It is the single source of truth the backend implements; the client SDK already consumes exactly this format.

## Motivation

Wordiy's headline value on Android is **zero‑touch integration**: an app adds two lines (`Wordiy.configure` + `attachBaseContext(Wordiy.wrap(base))`) and its *existing* call sites — `getString(R.string.x)`, `getString(R.string.x, arg)`, and `@string/x` in XML — start resolving OTA translations with no further changes.

That goal forces one hard constraint:

> **Android's native string formatting is positional printf.** `context.getString(@StringRes id, Object... formatArgs)` is implemented with `String.format`/`java.util.Formatter`, which substitutes arguments **by position** (`%s`, `%1$s`), never by name. The baseline `strings.xml` an app already ships uses exactly this syntax.

Consequences that motivate every decision in this spec:

1. **Named placeholders are impossible on the zero‑touch path.** `getString(id, "Sara")` provides a positional argument with no name. A value authored as `Hello, {name}` can never be filled from that call — there is no `name` to bind. (This is why Tolgee's named/ICU values are usable only via its explicit `t(key, map)` API, never via native `getString`; verified in Tolgee's source — its Android `getString` interception builds a positional `Indexed` parameter set that throws on non‑numeric placeholder names.)
2. **printf is zero‑conversion.** Because the baseline `strings.xml` is already printf, shipping printf in the OTA bundle means the OTA value and the bundled fallback format identically, through the same `String.format` call. No transformation, no dual syntax, no surprises.
3. **It matches the proven Android standard.** Both Lokalise and Tolgee's *Android* exports emit printf (`%s`). Tolgee's KMP SDK even defaults to its `Sprintf` formatter (not ICU) precisely because the Android export is printf. We are not inventing a format; we are adopting the de‑facto one.

ICU MessageFormat was considered and rejected for Android (see *Alternatives considered*). The earlier internal lean toward ICU was justified by cross‑platform unification with iOS; that justification no longer applies because **iOS is a separate SDK with its own exporter and bundle format** — the Android bundle stands alone.

## Proposed solution

A string value in the bundle is a printf format string. The app's call site supplies arguments positionally; the SDK renders with `String.format(locale, value, *args)`.

```json
// en.json
{
  "home_title":    "Welcome to Wordiy",
  "home_subtitle": "Translations delivered over the air",
  "home_greeting": "Hello, %1$s! Welcome back, %2$s"
}
```

```json
// ar.json  — note the two arguments are reordered for Arabic
{
  "home_title":    "أهلاً بك في وردي",
  "home_subtitle": "ترجمات تصل عبر الهواء",
  "home_greeting": "مرحباً بعودتك يا %2$s، أهلاً %1$s"
}
```

Consumed unchanged by native Android:

```kotlin
// zero-touch: the app's existing call site, no Wordiy-specific code
getString(R.string.home_greeting, firstName, lastName)
// → "Hello, Sara! Welcome back, Ahmad"   (en)
// → "مرحباً بعودتك يا Ahmad، أهلاً Sara"  (ar — args reordered by the %n$ indices)
```

or via the advanced, explicit API (positional):

```kotlin
Wordiy.t("home_greeting", firstName, lastName)
```

## Detailed design

### 1. Bundle envelope

* One JSON file per locale, named by BCP‑47 tag: `en.json`, `ar.json`, `pt-BR.json`.
* Top level is a flat object: `key → value`. **No nesting of keys**, no namespaces, no `version`/`type`/metadata fields inside the file. (Bundle version, checksum, etc. are delivered by the `/bundles/check` API, not inside the ZIP.)
* `value` is **either**:
  * a **string** → a text entry (this spec), or
  * an **object** → a plural entry (see [WOTA-0002](0002-android-ota-plurals.md)).
* The SDK distinguishes them **structurally** (string vs object). There is no `type` discriminator.

Keys must satisfy the canonical key‑naming rule in BACKEND-001 (canonical key naming) (Android resource‑entry‑name‑safe charset).

### 2. Placeholder grammar

Placeholders follow Java's `java.util.Formatter` (the engine behind Android `String.format` / `getString(id, args)`):

```
%[argument_index$][flags][width][.precision]conversion
```

The exporter MUST emit the **explicit‑indexed** forms; the SDK additionally accepts the bare forms (equivalent when arguments are consumed in order — see §3):

| Placeholder | Meaning | Argument type |
|---|---|---|
| `%1$s`, `%2$s`, … | string, explicitly indexed (1‑based) — **canonical / emitted** | any (via `toString`) |
| `%1$d`, `%2$d`, … | integer, explicitly indexed — **canonical / emitted** | `Int`/`Long` |
| `%s`, `%d` | bare string/integer (next positional arg) — **accepted by the SDK, not emitted** | as above |
| `%%` | a literal percent sign | — |

Other `java.util.Formatter` conversions (`%f`, `%x`, width/precision, etc.) are **permitted** by the engine but are **out of scope** for the exporter to emit automatically; only the indexed `%n$s`/`%n$d` forms and `%%` are guaranteed/specified. Floats and currency should be pre‑formatted by the app and passed as an indexed `%1$s`.

### 3. Explicit positional indices everywhere

`%1$s` is a **strict superset** of `%s`: it does everything bare `%s` does **plus** per‑locale reordering and argument reuse, and the SDK renders both identically. Because Wordiy owns the exporter, there is no reason to emit the weaker form. Therefore:

* The exporter **MUST** emit **explicit positional indices** for **every** placeholder — single‑ *and* multi‑argument: `%1$s`, `%2$s`, `%1$d`, … (never bare `%s`/`%d`).
* Indices are **1‑based** and refer to the same call‑site argument positions in **every** locale. A translation may place them in any order within the sentence (reordering) or repeat one, but must not invent new indices or drop existing ones.
* **Why uniform (not just multi‑arg):** one unconditional rule — no "bare for single, indexed for multi" carve‑out; reordering is always possible in every locale; it is Android‑lint‑clean (`StringFormatMatches`); and it structurally avoids the `String.format` footgun where **mixing** bare and indexed placeholders in one string throws `IllegalFormatException`.

The SDK still accepts bare `%s`/`%d` defensively (a stray bare placeholder renders rather than crashes), but **conforming bundles do not contain them**.

### 4. Argument signature consistency across locales

For a given key, **the set of argument indices and their types must be identical in every locale.** If `home_greeting` references `%1$s` and `%2$s` in English, the Arabic value must reference exactly `%1$s` and `%2$s` (in any order), with the same types. A locale that drops `%2$s` or changes `%2$s`→`%2$d` produces a runtime formatting mismatch.

The backend MUST validate this at export/publish time and reject inconsistent translations.

### 5. Escaping

* A literal `%` MUST be encoded as `%%`.
* JSON string escaping is normal JSON (e.g. `\"`, `\\`, `\n`). The `%`‑escaping is applied to the *decoded* string value.

### 6. Authoring → export mapping

Authors should not have to type printf in the dashboard. The recommended pipeline:

* Authors write human‑readable placeholders in the source string (e.g. labeled tokens `{firstName}`, `{lastName}` or the platform‑neutral form your editor uses).
* The **Android exporter** converts them to printf with **explicit positional indices assigned by first‑appearance order in the source (default/base) string**: the first distinct token → `%1$s`, the second → `%2$s`, etc.
* Every locale's translation uses those same indices; translators may place `%1$s`/`%2$s` anywhere in the sentence (reordering), but may not invent new indices or drop existing ones.
* Numeric tokens typed as integers are exported as `%1$d`, `%2$d`, …; anything pre‑formatted by the app uses an indexed `%1$s`. **Every** token gets an explicit index — including single‑placeholder strings.

This keeps authoring friendly while guaranteeing the positional, reorderable, Android‑native output this spec requires.

### 7. SDK consumption contract (informative)

So backend and SDK agree on behavior:

* **Resolution order** at a call site: OTA bundle value → app `strings.xml` (locale‑aware) → `null`. Whichever provides the key wins; both are printf so formatting is identical.
* **Rendering:** the SDK calls `String.format(locale, value, *callSiteArgs)`. The `locale` is the active Wordiy locale, so `%1$d` is rendered with locale‑appropriate digits/grouping (e.g. Arabic‑Indic numerals).
* **No args → no formatting:** for `getString(id)` / `t(key)` with zero arguments, the SDK returns the value **verbatim** (it does not run `String.format`). A value containing `%1$s` but read with no args is returned literally — matching native Android.
* **Never crashes:** if `String.format` throws (arg count/type mismatch, malformed specifier), the SDK returns the **raw pattern** rather than throwing. A mismatch is therefore a *visible* but non‑fatal defect — which is exactly why §4's validation matters.

### 8. Worked examples

Single argument (still explicitly indexed):

```json
{ "cart_checkout_for": "Checkout for %1$s" }
```

Two arguments, reordered per locale (explicit indices required):

```json
// en.json
{ "invite_text": "%1$s invited you to %2$s" }
// de.json
{ "invite_text": "%1$s hat dich zu %2$s eingeladen" }
// ja.json — different word order, same indices
{ "invite_text": "%2$s に %1$s さんが招待しました" }
```

Literal percent:

```json
{ "battery_level": "Battery at %1$d%%" }
```

## Source compatibility

*(Interpreted for this domain: compatibility with existing bundles, exporters, and apps.)*

* **Apps:** zero‑touch. Existing `getString`/`getString(id, args)`/XML call sites work unchanged because both the OTA value and the baseline `strings.xml` are printf.
* **Existing bundles:** the current demo bundle already used printf for plain strings; only previously‑proposed ICU placeholder values (`{0}`/`{name}`) would need re‑export. No ICU bundle has shipped to production, so there is no migration burden.
* **Key naming:** unchanged; governed by BACKEND-001 (canonical key naming).

## ABI compatibility

*(Interpreted for this domain: wire‑format stability and versioning.)*

* Bundles are **immutable per version**: a given bundle version always returns identical bytes. Any content change ships a new version (the SDK never re‑fetches an installed version).
* The placeholder format is **forward‑compatible** with the plural spec: because text is a string and a plural is an object, adding plural keys does not affect text parsing.
* If a future format revision is needed, it ships as a new bundle version; the SDK's structural parsing (string = text) tolerates added object‑typed keys it understands per [WOTA-0002](0002-android-ota-plurals.md).

## Implications on adoption

**Backend work:**
1. Add/confirm an **Android export target** that emits printf with **explicit positional indices** (§3, §6).
2. Implement the **authoring→printf mapping** (named/labeled tokens → `%1$s`, `%2$s` by source order).
3. Add **publish‑time validation**: argument‑index/type consistency across all locales for each key (§4); reject on mismatch with a clear error.
4. Emit flat per‑locale JSON, one file per locale, no `type` field (§1).

**SDK work:** complete. `TranslationRepository` renders text via `String.format`; `Args` is positional (`None`/`Indexed`); public API is positional (`t(key)`, `t(key, vararg)`, `tPlural(...)`). No client change needed when the backend ships this format.

## Future directions

* **Typed/format conversions** (`%f`, currency, dates) with explicit locale formatting, if a real need appears. Today the app pre‑formats and passes an indexed `%1$s`.
* **Inline markup** (a small bold/italic/link tag subset) within text values — out of scope here; would be a separate spec.
* **Named placeholders for the advanced `t()` API only** (never the zero‑touch path) — explicitly *not* planned, to keep one format. Listed only to record it was considered.

## Alternatives considered

* **ICU MessageFormat with numbered args (`{0}`, `{1}`).** Works with positional args, and the SDK could render it (i18n4k). Rejected: it diverges from both competitors' Android exports, requires a named→numbered conversion step, and creates a two‑syntax world (baseline `strings.xml` is `%1$s`, OTA would be `{0}`) for no Android‑side benefit now that iOS is decoupled.
* **ICU with named args (`{name}`).** Most authoring‑friendly, but **unusable on the zero‑touch path** (native `getString(id, args)` is positional; there is no name to bind). Would force every variable string through `Wordiy.t(key, map)`, defeating the zero‑touch hero. Rejected.
* **Lokalise‑style envelope** (`{version, languages:[{iso, items:[{type, key, value}]}]}` with a `type` discriminator and stringified plural values). More verbose; the `type` field and stringified inner JSON are redundant given structural inference. Rejected in favor of Tolgee‑style flat per‑locale JSON.

## Acknowledgments

Grounded in source‑level inspection of the Tolgee KMP SDK (`TolgeeResources`, `TolgeeMessageParams`, `TranslationSprintf`) and the real Android exports of Tolgee and Lokalise, plus on‑device validation of the Wordiy Android SDK.
