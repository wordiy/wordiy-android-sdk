package io.wordiy.sdk.internal.translations

import de.comahe.i18n4k.cldr.plurals.PluralCategory
import de.comahe.i18n4k.cldr.plurals.PluralRule
import de.comahe.i18n4k.cldr.plurals.PluralRuleType
import io.wordiy.sdk.internal.Args
import io.wordiy.sdk.internal.bundle.InstalledBundle
import org.json.JSONObject
import java.io.File
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicReference

/**
 * In-memory translation lookup over the active bundle, using the native Android (printf) model:
 *
 * - a **plain string** value is text, formatted with `String.format` (`%s`, `%1$s`, `%d`);
 * - a **JSON object** value is a plural, keyed by CLDR category (`zero/one/two/few/many/other`),
 *   each a printf string. The category is selected for the count via CLDR rules, then formatted.
 *
 * This mirrors `getString(id, args)` -> `String.format` and `getQuantityString(id, n, args)` ->
 * category select + `String.format`. No ICU MessageFormat (see the Android export decision).
 *
 * Each locale's JSON is parsed lazily on first use; the parse cache is cleared on bundle swap.
 * [bundleLookup] is bundle-only (no resource fallback) — that composition lives in the facade.
 */
internal class TranslationRepository {

    private val active = AtomicReference<InstalledBundle?>(null)
    private val localeEntries = ConcurrentHashMap<String, Map<String, Entry>>()

    fun setActive(bundle: InstalledBundle?) {
        active.set(bundle)
        localeEntries.clear()
    }

    fun availableLocaleTags(): List<String> = active.get()?.localeTags ?: emptyList()

    /** Renders [key] for [localeTag] (with BCP-47 fallback) using [args]; null if absent in the bundle. */
    fun bundleLookup(key: String, localeTag: String, args: Args): String? {
        val bundle = active.get() ?: return null
        for (tag in LocaleResolver.resolve(localeTag, bundle.localeTags.toSet())) {
            val entry = entriesFor(tag, bundle)?.get(key) ?: continue
            return render(entry, tag, args)
        }
        return null
    }

    /** Renders an entry; never throws — on a bad printf pattern it returns the raw pattern. */
    private fun render(entry: Entry, localeTag: String, args: Args): String? {
        val locale = Locale.forLanguageTag(localeTag)
        return when (entry) {
            is Entry.Text -> format(locale, entry.value, args.formatArgs())
            is Entry.Plural -> {
                val category = args.pluralCount()
                    ?.let { selectCategory(it, locale) }
                    ?: PluralCategory.OTHER.id
                val pattern = entry.byCategory[category]
                    ?: entry.byCategory[PluralCategory.OTHER.id]
                    ?: return null
                format(locale, pattern, args.formatArgs())
            }
        }
    }

    private fun selectCategory(count: Int, locale: Locale): String =
        PluralRule.createOrDefault(locale, PluralRuleType.CARDINAL).select(count.toLong())?.id
            ?: PluralCategory.OTHER.id

    private fun format(locale: Locale, pattern: String, formatArgs: List<Any?>): String {
        if (formatArgs.isEmpty()) return pattern
        return runCatching { String.format(locale, pattern, *formatArgs.toTypedArray()) }
            .getOrDefault(pattern)
    }

    private fun entriesFor(tag: String, bundle: InstalledBundle): Map<String, Entry>? {
        localeEntries[tag]?.let { return it }
        val file = File(bundle.dir, "$tag.json")
        if (!file.isFile) return null
        val parsed = parse(file) ?: return null
        return parsed.also { localeEntries[tag] = it }
    }

    private fun parse(file: File): Map<String, Entry>? = runCatching {
        val json = JSONObject(file.readText())
        buildMap {
            val keys = json.keys()
            while (keys.hasNext()) {
                val k = keys.next()
                put(k, json.toEntry(k))
            }
        }
    }.getOrNull()

    /** A string value is text; a JSON object is a plural category map. */
    private fun JSONObject.toEntry(key: String): Entry =
        when (val value = get(key)) {
            is JSONObject -> Entry.Plural(value.toCategoryMap())
            else -> Entry.Text(value.toString())
        }

    private fun JSONObject.toCategoryMap(): Map<String, String> = buildMap {
        val keys = keys()
        while (keys.hasNext()) {
            val category = keys.next()
            put(category, getString(category))
        }
    }

    /** A parsed bundle entry: either a printf text value or a CLDR plural category map. */
    private sealed interface Entry {
        data class Text(val value: String) : Entry
        data class Plural(val byCategory: Map<String, String>) : Entry
    }
}
