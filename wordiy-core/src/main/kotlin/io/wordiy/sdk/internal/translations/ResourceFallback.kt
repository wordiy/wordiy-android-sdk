package io.wordiy.sdk.internal.translations

import android.content.Context
import android.content.res.Configuration
import android.content.res.Resources
import io.wordiy.sdk.internal.Args
import java.util.Locale

/** Resolves a key against the app's bundled `strings.xml` when the OTA bundle has no value for it. */
internal fun interface ResourceFallback {
    fun resolve(key: String, localeTag: String, args: Args): String?
}

/**
 * [ResourceFallback] over Android resources: maps the key to a `R.string` via `getIdentifier`
 * (dotted keys are valid resource entry names) and reads it in the requested locale via a
 * `createConfigurationContext`-configured [Resources]. Best-effort; returns null if not a resource.
 *
 * Tested under Robolectric in the Views phase; the JVM unit tests inject a fake.
 */
internal class AndroidResourceFallback(private val context: Context) : ResourceFallback {

    @Suppress("DiscouragedApi") // getIdentifier is the intended mechanism for key->resId here
    override fun resolve(key: String, localeTag: String, args: Args): String? {
        val resId = context.resources.getIdentifier(key, "string", context.packageName)
        if (resId == 0) return null
        val resources = localeResources(localeTag)
        return runCatching {
            when (args) {
                is Args.Indexed -> resources.getString(resId, *args.list.toTypedArray())
                else -> resources.getString(resId)
            }
        }.getOrNull()
    }

    private fun localeResources(localeTag: String): Resources {
        val locale = Locale.forLanguageTag(localeTag)
        val config = Configuration(context.resources.configuration).apply { setLocale(locale) }
        return context.createConfigurationContext(config).resources
    }
}
