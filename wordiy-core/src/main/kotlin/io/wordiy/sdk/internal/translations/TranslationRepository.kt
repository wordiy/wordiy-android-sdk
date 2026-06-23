package io.wordiy.sdk.internal.translations

import de.comahe.i18n4k.Locale
import de.comahe.i18n4k.forLocaleTag
import de.comahe.i18n4k.i18n4kInitCldrPluralRules
import de.comahe.i18n4k.messages.MessageBundle
import de.comahe.i18n4k.messages.formatter.MessageParameters
import de.comahe.i18n4k.messages.formatter.MessageParametersEmpty
import de.comahe.i18n4k.messages.formatter.MessageParametersMap
import de.comahe.i18n4k.messages.providers.MessagesProvider
import io.wordiy.sdk.internal.Args
import io.wordiy.sdk.internal.bundle.InstalledBundle
import org.json.JSONObject
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicReference

/** CLDR plural rules are initialized once, on first bundle construction. */
private val cldrInit: Boolean by lazy { i18n4kInitCldrPluralRules(); true }

/**
 * In-memory translation lookup over the active bundle. Each locale's JSON is parsed lazily on first
 * use and held as an i18n4k [MessageBundle] for ICU rendering (plurals/variables). The active bundle
 * is swapped atomically on install; the parse cache is cleared on swap.
 *
 * [bundleLookup] is bundle-only (no resource fallback) — that composition lives in the facade.
 */
internal class TranslationRepository {

    private val active = AtomicReference<InstalledBundle?>(null)
    private val localeBundles = ConcurrentHashMap<String, LocaleBundle>()

    fun setActive(bundle: InstalledBundle?) {
        active.set(bundle)
        localeBundles.clear()
    }

    fun availableLocaleTags(): List<String> = active.get()?.localeTags ?: emptyList()

    /** Renders [key] for [localeTag] (with BCP-47 fallback) using [args]; null if absent in the bundle. */
    fun bundleLookup(key: String, localeTag: String, args: Args): String? {
        val bundle = active.get() ?: return null
        val params = args.toMessageParameters()
        for (tag in LocaleResolver.resolve(localeTag, bundle.localeTags.toSet())) {
            val result = localeBundleFor(tag, bundle)?.format(key, params)
            if (result != null) return result
        }
        return null
    }

    private fun localeBundleFor(tag: String, bundle: InstalledBundle): LocaleBundle? {
        localeBundles[tag]?.let { return it }
        val file = File(bundle.dir, "$tag.json")
        if (!file.isFile) return null
        val entries = parse(file) ?: return null
        return LocaleBundle(tag, entries).also { localeBundles[tag] = it }
    }

    private fun parse(file: File): List<Pair<String, String>>? = runCatching {
        val json = JSONObject(file.readText())
        buildList {
            val keys = json.keys()
            while (keys.hasNext()) {
                val k = keys.next()
                add(k to json.getString(k))
            }
        }
    }.getOrNull()

    private fun Args.toMessageParameters(): MessageParameters {
        val map = toParameterMap()
        return if (map.isEmpty()) MessageParametersEmpty else MessageParametersMap(map)
    }

    /** One locale's translations as an i18n4k bundle (one registered provider). */
    private class LocaleBundle(
        localeTag: String,
        private val entries: List<Pair<String, String>>,
    ) : MessageBundle() {

        private val locale: Locale = forLocaleTag(localeTag)
        private val keyIndex: Map<String, Int> =
            entries.mapIndexed { index, (key, _) -> key to index }.toMap()

        init {
            @Suppress("UNUSED_EXPRESSION") cldrInit
            registerTranslation(object : MessagesProvider {
                override val locale: Locale = this@LocaleBundle.locale
                override val size: Int = entries.size
                override fun get(index: Int): String? = entries.getOrNull(index)?.second
            })
        }

        /** Renders [key] with [params]; on malformed ICU returns the raw pattern (never throws). */
        fun format(key: String, params: MessageParameters): String? {
            val index = keyIndex[key] ?: return null
            val raw = entries[index].second
            return try {
                getLocalizedStringN(key, index, params)?.toString(locale) ?: raw
            } catch (e: Exception) {
                raw
            }
        }
    }
}
