package io.wordiy.views

import android.content.res.Resources
import io.wordiy.sdk.Wordiy

/**
 * A [Resources] wrapper that serves OTA translations for `getString`/`getText`/`getQuantityString`,
 * falling back to the bundled value ([base]) when the OTA bundle has no entry for the key.
 *
 * The key is the resource entry name (`getResourceEntryName`), e.g. `R.string.screen_welcome` ->
 * `"screen_welcome"`. Dotted entry names (`screen.welcome`) are preserved and match bundle keys.
 * [base] is configured for the active locale by [WordiyContextWrapper], so the fallback is
 * locale-correct.
 */
internal class WordiyResources(
    private val base: Resources,
) : Resources(base.assets, base.displayMetrics, base.configuration) {

    private fun key(resId: Int): String? = ResourceNameCache.entryName(base, resId)

    override fun getString(id: Int): String =
        key(id)?.let { Wordiy.bundleString(it) } ?: base.getString(id)

    override fun getString(id: Int, vararg formatArgs: Any?): String =
        key(id)?.let { Wordiy.bundleString(it, formatArgs) } ?: base.getString(id, *formatArgs)

    override fun getText(id: Int): CharSequence =
        key(id)?.let { Wordiy.bundleString(it) } ?: base.getText(id)

    override fun getText(id: Int, def: CharSequence?): CharSequence? =
        key(id)?.let { Wordiy.bundleString(it) } ?: base.getText(id, def)

    override fun getQuantityString(id: Int, quantity: Int): String =
        key(id)?.let { Wordiy.bundlePlural(it, quantity, emptyArray()) }
            ?: base.getQuantityString(id, quantity)

    override fun getQuantityString(id: Int, quantity: Int, vararg formatArgs: Any?): String =
        key(id)?.let { Wordiy.bundlePlural(it, quantity, formatArgs) }
            ?: base.getQuantityString(id, quantity, *formatArgs)

    override fun getQuantityText(id: Int, quantity: Int): CharSequence =
        key(id)?.let { Wordiy.bundlePlural(it, quantity, emptyArray()) }
            ?: base.getQuantityText(id, quantity)

    // String/text arrays are not OTA-overridable in v1 — delegate to the bundled resources.
    override fun getStringArray(id: Int): Array<String> = base.getStringArray(id)

    override fun getTextArray(id: Int): Array<CharSequence> = base.getTextArray(id)
}
