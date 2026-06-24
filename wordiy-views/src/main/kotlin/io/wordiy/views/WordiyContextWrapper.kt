package io.wordiy.views

import android.content.Context
import android.content.ContextWrapper
import android.content.res.Configuration
import android.content.res.Resources
import android.view.LayoutInflater
import io.wordiy.sdk.Wordiy

/**
 * A [ContextWrapper] whose [getResources] returns a [WordiyResources] (OTA translations with bundled
 * fallback). The base is configured for Wordiy's active locale, so non-OTA strings — and number/date
 * formatting — follow the selected language too.
 */
internal class WordiyContextWrapper private constructor(base: Context) : ContextWrapper(base) {

    private val wordiyResources: Resources by lazy(LazyThreadSafetyMode.NONE) {
        WordiyResources(super.getResources())
    }
    private var layoutInflater: LayoutInflater? = null

    override fun getResources(): Resources = wordiyResources

    /**
     * Re-wrap any configuration context AppCompat derives from us. `AppCompatDelegate` applies its
     * night-mode/locale overrides by calling [createConfigurationContext], which builds a *fresh*
     * plain [Resources] and would otherwise drop our [WordiyResources]. Wrapping the result keeps
     * `getString`/XML resolving OTA translations through the whole AppCompat context chain.
     */
    override fun createConfigurationContext(overrideConfiguration: Configuration): Context =
        WordiyContextWrapper(super.createConfigurationContext(overrideConfiguration))

    override fun getSystemService(name: String): Any? {
        if (name == LAYOUT_INFLATER_SERVICE) {
            layoutInflater?.let { return it }
            val base = super.getSystemService(name) as? LayoutInflater ?: return null
            val cloned = base.cloneInContext(this)
            // Chain to whatever factory the cloned inflater already carries (e.g. AppCompat's).
            cloned.factory2 = WordiyInflaterFactory(cloned.factory, cloned.factory2)
            layoutInflater = cloned
            return cloned
        }
        return super.getSystemService(name)
    }

    companion object {
        /** Lenient + idempotent wrap. Returns [base] unchanged if not configured or already wrapped. */
        fun wrap(base: Context): Context {
            if (!Wordiy.isConfigured) return base
            if (base is WordiyContextWrapper) return base
            if (base.resources is WordiyResources) return base
            val config = Configuration(base.resources.configuration).apply {
                setLocale(Wordiy.currentLocale)
            }
            return WordiyContextWrapper(base.createConfigurationContext(config))
        }
    }
}
