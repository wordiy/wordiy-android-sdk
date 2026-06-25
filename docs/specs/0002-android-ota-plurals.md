# Android OTA bundle: plurals

* Proposal: WOTA-0002
* Authors: Wordiy Mobile SDK team
* Review Manager: TBD
* Status: **Awaiting backend implementation** (SDK side implemented)
* Implementation (SDK): `wordiy-android-sdk` — `wordiy-core/.../internal/translations/TranslationRepository.kt` (CLDR selection via i18n4k `PluralRule`), `wordiy-views/.../WordiyResources.kt` (`getQuantityString` interception)
* Related: [WOTA-0001 — Android OTA bundle: placeholders](0001-android-ota-placeholders.md); BACKEND-001 — canonical key naming (separate backend ticket, in the research workspace)
* Supersedes: the plural portion of `tickets/BACKEND-002-bundle-format.md`

## Summary of changes

This spec defines how **plurals** are represented in the Wordiy **Android** OTA translation bundle.

A plural value is a **JSON object keyed by CLDR plural category** (`zero`, `one`, `two`, `few`, `many`, `other`). Each category maps to a **printf string** governed by [WOTA-0001](0001-android-ota-placeholders.md). At runtime the SDK selects the category for the count using the locale's CLDR **cardinal** rules, then formats the chosen string.

```json
// en.json
{ "cart_item_count": { "one": "%1$d item", "other": "%1$d items" } }
```

This is the native Android plurals model (`<plurals>` + `getQuantityString`) carried over the wire, and it matches the Android plural exports of both Lokalise and Tolgee. **No ICU MessageFormat plural syntax** (`{count, plural, …}`) is used on Android.

This is a **backend export‑format** spec and the single source of truth the backend implements; the client SDK already consumes exactly this format.

## Motivation

Android's native plural mechanism is `res/values/strings.xml` `<plurals>` resources resolved by `getQuantityString(@PluralsRes id, int quantity, Object... formatArgs)`. The platform selects a *quantity string* by the count using CLDR rules, then applies printf formatting.

To keep Wordiy **zero‑touch**, the OTA representation must drop straight into that model:

1. **`getQuantityString(id, n, args)` must "just work."** The SDK intercepts it, so the OTA value must carry exactly what the platform needs: per‑category strings plus printf placeholders.
2. **Plurals are grammatical, not arithmetic.** Languages differ in how many plural forms they have and which counts map to which form (English: 2 forms; Arabic: 6). A single ICU string *can* encode this, but the native and de‑facto‑standard representation is a **category map**, which is also what `<plurals>` is. Both Lokalise (`type: 2`, a category map) and Tolgee's Android export (a category‑keyed object) use it.
3. **Consistency with text.** [WOTA-0001](0001-android-ota-placeholders.md) chose printf for variables. Mixing printf variables with ICU plurals would force the SDK to detect and run two formatting engines and make the bundle ambiguous. A category map of printf strings keeps **one** model end‑to‑end.

Why not ICU `{count, plural, …}` even though i18n4k could render it: it would reintroduce a second syntax alongside printf text, diverge from both competitors' Android exports, and buy nothing now that iOS (which has its own exporter) is decoupled. The SDK keeps i18n4k **only** for CLDR category *selection*, not for message rendering.

## Proposed solution

A plural value is an object whose keys are CLDR cardinal categories and whose values are printf strings:

```json
// en.json
{
  "cart_item_count": { "one": "%1$d item", "other": "%1$d items" }
}
```

```json
// ar.json — Arabic uses all six CLDR categories
{
  "cart_item_count": {
    "zero":  "لا عناصر",
    "one":   "عنصر واحد",
    "two":   "عنصران",
    "few":   "%1$d عناصر",
    "many":  "%1$d عنصرًا",
    "other": "%1$d عنصر"
  }
}
```

Consumed unchanged by native Android:

```kotlin
// zero-touch: existing call site. Pass the count for selection AND as the %1$d arg,
// exactly as Android's getQuantityString already requires.
getQuantityString(R.plurals.cart_item_count, n, n)
// n = 1  → "1 item"     (en, category "one")
// n = 5  → "5 items"    (en, category "other")
// n = 3  → "3 عناصر"    (ar, category "few")
```

or via the advanced API:

```kotlin
Wordiy.tPlural("cart_item_count", n, n)
```

## Detailed design

### 1. Shape and structural typing

* A plural value is a **JSON object**; a text value is a **JSON string** ([WOTA-0001](0001-android-ota-placeholders.md)). The SDK distinguishes them **structurally** — no `type` field.
* Object keys are CLDR cardinal category names: `zero`, `one`, `two`, `few`, `many`, `other`.
* Object values are printf strings, following the placeholder grammar, indexing, escaping, and consistency rules of [WOTA-0001](0001-android-ota-placeholders.md).
* The key itself obeys BACKEND-001 (canonical key naming).

### 2. CLDR categories are grammatical, not numeric — the critical point

The category names are **CLDR grammatical categories**, *not* literal numbers. `"zero"` does **not** mean "when the count is 0," `"one"` does not mean "exactly the digit 1" in every language, and `"two"` does not mean "the count is 2" except where the language's rules say so.

The mapping from a count to a category is defined per language by the [Unicode CLDR cardinal plural rules](https://www.unicode.org/cldr/charts/47/supplemental/language_plural_rules.html). Examples:

**English (`en`)** — 2 categories:

| Count | Category |
|---|---|
| 1 | `one` |
| 0, 2, 3, 4, … | `other` |

So in English, **count 0 selects `other`** ("0 items"), *not* `zero`. English has no `zero` category; emitting one would be dead data.

**Arabic (`ar`)** — 6 categories:

| Count (n) | Category |
|---|---|
| 0 | `zero` |
| 1 | `one` |
| 2 | `two` |
| n % 100 = 3..10  (3–10, 103–110, …) | `few` |
| n % 100 = 11..99 (11–99, 111–199, …) | `many` |
| everything else (100, 101, 102, 200, …) | `other` |

The backend MUST emit, for each locale, the category set that the locale's CLDR rules actually use — no more, no less. The SDK selects via the same CLDR rules (the i18n4k `PluralRule` CLDR data, which works on `minSdk 21`; `android.icu.PluralRules` is API 24+ and is intentionally not used).

### 3. `other` is mandatory

* Every plural value **MUST** include the `other` category in every locale. `other` is the universal fallback (every language defines it).
* **SDK fallback:** if the count selects a category that is absent from the object, the SDK falls back to `other`. If `other` is also absent, the lookup returns `null` (and the call site falls back to the app's bundled `<plurals>` resource, then to no value). Backend MUST NOT rely on this fallback — it MUST always emit `other`.

### 4. The count argument and placeholders

* Inside a category string, the count is rendered with the explicitly‑indexed `%1$d`, following [WOTA-0001](0001-android-ota-placeholders.md) §3 (explicit indices everywhere). The count is conventionally argument 1; additional variables are `%2$s`, `%3$d`, … (e.g. `"%1$d items in %2$s"`).
* **Selection vs. substitution are separate.** The count is used to *select* the category; it is substituted into the string only if the string contains a `%1$d` and the caller passes it. This mirrors native Android exactly: `getQuantityString(id, n, n)` — the first `n` selects, the second is the `%1$d` argument. The SDK does **not** auto‑inject the count; it formats with the caller's `formatArgs`.
* A category string may legitimately contain **no** placeholder (e.g. Arabic `"two": "عنصران"`, English `"one": "%1$d item"` vs a hypothetical `"one": "one item"`). The SDK returns such a string verbatim.
* Additional variables beyond the count are positional printf args, same rules as [WOTA-0001](0001-android-ota-placeholders.md) §3–4 (explicit indices, type/arity consistency across locales **and** across categories within a locale).

### 5. Cardinal only

* This spec covers **cardinal** plurals ("1 item", "5 items"). **Ordinals** ("1st", "2nd", "3rd") are out of scope for v1 (native Android has no ordinal resource type; the SDK selects with `PluralRuleType.CARDINAL`). See *Future directions*.

### 6. No exact‑value special cases

* CLDR categories are grammatical buckets; they cannot express "exactly 0" or "exactly 1" wording that differs from the grammatical form (an ICU‑MessageFormat `=0`/`=1` feature). If a string needs special wording for a literal count (e.g. "No items" for 0 in English, where 0 is grammatically `other`), author it **into the `other` form with no placeholder** only if it's acceptable for all `other` counts — otherwise it is **not** expressible in this model and must be handled at the call site by the app. Recorded as a *Future direction*.

### 7. SDK consumption contract (informative)

* **Interception:** `getQuantityString(id, quantity[, args])` → `WordiyResources` → `Wordiy.bundlePlural(key, quantity, args)`; advanced `Wordiy.tPlural(key, quantity, vararg args)`.
* **Selection:** `PluralRule.createOrDefault(activeLocale, CARDINAL).select(quantity).id` → category id; absent → `other`; `other` absent → `null`.
* **Rendering:** `String.format(activeLocale, selectedCategoryString, *callSiteArgs)`; on a format error, returns the raw category string (never throws). Locale‑aware digits apply (Arabic‑Indic numerals for `ar`).
* **Resolution order:** OTA plural object → app `<plurals>` resource → `null`.

### 8. Worked example (full round trip)

```json
// en.json
{ "cart_item_count": { "one": "%1$d item",  "other": "%1$d items" } }
// pl.json — Polish: one / few / many / other
{ "cart_item_count": { "one": "%1$d produkt", "few": "%1$d produkty", "many": "%1$d produktów", "other": "%1$d produktu" } }
```

```kotlin
getQuantityString(R.plurals.cart_item_count, 1, 1) // en → "1 item"
getQuantityString(R.plurals.cart_item_count, 5, 5) // en → "5 items"   (other)
getQuantityString(R.plurals.cart_item_count, 0, 0) // en → "0 items"   (other — English has no zero)
getQuantityString(R.plurals.cart_item_count, 2, 2) // pl → "2 produkty" (few)
getQuantityString(R.plurals.cart_item_count, 5, 5) // pl → "5 produktów"(many)
```

### 9. Acceptance criteria

1. A plural exports as a JSON **object** with CLDR cardinal category keys; a non‑plural string exports as a JSON **string**. No `type` field anywhere.
2. Every plural object includes **`other`** in **every** locale.
3. Each locale's plural object contains **exactly** the categories its CLDR cardinal rules define (e.g. `en` → `{one, other}`; `ar` → `{zero, one, two, few, many, other}`).
4. Category strings are printf and obey [WOTA-0001](0001-android-ota-placeholders.md) (explicit positional indices everywhere — the count is `%1$d`, `%%` for a literal percent, cross‑locale and cross‑category arg consistency).
5. A round‑trip sample (`en` + `ar`, plus one West‑Slavic language such as `pl`) selects the correct category for representative counts and formats with the count argument.
6. No ICU plural syntax (`{count, plural, …}`), no `#`, no stringified inner JSON.

## Source compatibility

*(Compatibility with existing bundles, exporters, and apps.)*

* **Apps:** zero‑touch — existing `getQuantityString(id, n, args)` call sites work unchanged; the OTA category map and the app's bundled `<plurals>` resource render identically (printf).
* **Existing bundles:** no plural has shipped to production yet; the previously‑proposed ICU plural string (`{count, plural, …}`) is replaced by the category map. No migration burden.

## ABI compatibility

*(Wire‑format stability and versioning.)*

* Bundles are **immutable per version**; content changes ship as new versions.
* **Forward‑compatible category handling:** the SDK ignores unknown object keys and falls back to `other` for missing ones, so adding/removing CLDR categories in future data updates does not break older clients.
* Structural typing (string = text, object = plural) means plural keys can be added to a bundle without affecting text parsing ([WOTA-0001](0001-android-ota-placeholders.md)).

## Implications on adoption

**Backend work:**
1. Export plurals as a **category‑keyed object** of printf strings (§1), per‑locale, emitting the locale's CLDR cardinal category set (§2) and always including `other` (§3).
2. Reuse the [WOTA-0001](0001-android-ota-placeholders.md) placeholder pipeline for category strings (indices, escaping, consistency) — and extend consistency validation to be **uniform across categories** within a locale (§4).
3. Validate at publish time: object‑typed value ⇒ keys ⊆ {zero,one,two,few,many,other}, `other` present, categories match the locale's CLDR set (§9).

**SDK work:** complete. `TranslationRepository` parses object values as plurals, selects via i18n4k `PluralRule` (CLDR, minSdk 21), and renders with `String.format`; `Args.Plural(count, extra)` carries the count for selection and the positional args for substitution.

## Future directions

* **Ordinals** (`PluralRuleType.ORDINAL`, "1st/2nd/3rd") if a need arises — would add an ordinal‑typed entry or a sibling key convention.
* **Exact‑value special cases** ("No items" for exactly 0) — would require an opt‑in mechanism (e.g. an `"=0"` key) layered on the category map; deliberately excluded from v1 (§6).
* **Gender/select** variants — not expressible in the category map; would be a separate spec if required, and would be the strongest argument to revisit a richer (ICU‑like) format. Recorded, not planned.

## Alternatives considered

* **ICU MessageFormat plural string** (`"{count, plural, one {# item} other {# items}}"`). Flat (one string), expressive, and renderable by i18n4k. Rejected for Android: reintroduces a second syntax alongside printf text (ambiguous bundle, two engines), diverges from both competitors' Android exports, and provides no Android‑side benefit now that iOS is decoupled. (i18n4k is still used — but only for CLDR category *selection*, not message rendering.)
* **Lokalise‑style `type: 2` + stringified category map** (`"value": "{\"one\":\"…\",\"other\":\"…\"}"`). Redundant given structural typing; the stringified inner JSON is awkward to author and validate. Rejected in favor of a real nested object.
* **Android `<plurals>` XML over the wire.** Native, but XML is heavier and not how the rest of the bundle (JSON) is shaped. The category‑object is the JSON equivalent and keeps one envelope.

## Acknowledgments

Grounded in source‑level inspection of the Tolgee KMP SDK (`TranslationSprintf`, `getPluralName`, `PluralRule`) and the real Android plural exports of Tolgee and Lokalise, the Unicode CLDR cardinal plural rules, and on‑device validation of the Wordiy Android SDK (en/ar category selection).
