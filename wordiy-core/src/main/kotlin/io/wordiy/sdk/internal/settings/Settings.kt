package io.wordiy.sdk.internal.settings

import org.json.JSONObject
import java.io.File

/**
 * SDK-owned preferences persisted as `settings.json` (separate from the bundle cache; a desync here
 * is harmless). Currently just the user-selected locale. Takes a [File] so it is JVM-unit-testable.
 */
internal class Settings(private val file: File) {

    fun readSelectedLocaleTag(): String? = runCatching {
        if (!file.isFile) return null
        JSONObject(file.readText()).optString(KEY_LOCALE, "").ifBlank { null }
    }.getOrNull()

    fun writeSelectedLocaleTag(tag: String?) {
        runCatching {
            file.parentFile?.mkdirs()
            val json = if (file.isFile) JSONObject(file.readText()) else JSONObject()
            if (tag == null) json.remove(KEY_LOCALE) else json.put(KEY_LOCALE, tag)
            file.writeText(json.toString())
        }
    }

    private companion object {
        const val KEY_LOCALE = "selectedLocale"
    }
}
