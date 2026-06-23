package io.wordiy.sdk.internal.translations

import io.wordiy.sdk.internal.Args
import io.wordiy.sdk.internal.bundle.InstalledBundle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class TranslationRepositoryTest {

    @get:Rule
    val tmp = TemporaryFolder()

    private fun repoWith(vararg locales: Pair<String, String>): TranslationRepository {
        val dir = tmp.newFolder("gen")
        locales.forEach { (tag, json) -> File(dir, "$tag.json").writeText(json) }
        return TranslationRepository().apply {
            setActive(InstalledBundle("1.0.0", dir, locales.map { it.first }))
        }
    }

    @Test
    fun plainString_isReturned() {
        val repo = repoWith("en" to """{"welcome":"Welcome to Wordiy"}""")
        assertEquals("Welcome to Wordiy", repo.bundleLookup("welcome", "en", Args.None))
    }

    @Test
    fun namedArgument_isInterpolated() {
        val repo = repoWith("en" to """{"greeting":"Hello, {name}"}""")
        assertEquals("Hello, Sara", repo.bundleLookup("greeting", "en", Args.Named(mapOf("name" to "Sara"))))
    }

    @Test
    fun englishPlural_selectsCldrCategory() {
        // Count is referenced as {count}; i18n4k does not support the ICU `#` shorthand.
        val repo = repoWith(
            "en" to """{"items":"{count, plural, one {{count} item} other {{count} items}}"}""",
        )
        assertEquals("1 item", repo.bundleLookup("items", "en", Args.Plural(1)))
        assertEquals("5 items", repo.bundleLookup("items", "en", Args.Plural(5)))
    }

    @Test
    fun arabicPlural_selectsRicherCldrCategories() {
        val repo = repoWith(
            "ar" to """{"items":"{count, plural, zero {صفر} one {واحد} two {اثنان} few {قليل} many {كثير} other {آخر}}"}""",
        )
        assertEquals("صفر", repo.bundleLookup("items", "ar", Args.Plural(0)))
        assertEquals("واحد", repo.bundleLookup("items", "ar", Args.Plural(1)))
        assertEquals("اثنان", repo.bundleLookup("items", "ar", Args.Plural(2)))
        assertEquals("قليل", repo.bundleLookup("items", "ar", Args.Plural(3)))  // few: 3-10
        assertEquals("كثير", repo.bundleLookup("items", "ar", Args.Plural(11))) // many: 11-99
    }

    @Test
    fun missingKey_returnsNull() {
        val repo = repoWith("en" to """{"welcome":"Welcome"}""")
        assertNull(repo.bundleLookup("nope", "en", Args.None))
    }

    @Test
    fun regionLocale_fallsBackToLanguage() {
        val repo = repoWith("en" to """{"welcome":"Welcome"}""")
        assertEquals("Welcome", repo.bundleLookup("welcome", "en-US", Args.None))
    }

    @Test
    fun malformedIcu_neverThrows_andReturnsBestEffort() {
        val raw = "{count, plural, one {oops" // unterminated ICU
        val repo = repoWith("en" to JSONObjectOf("broken" to raw))
        // i18n4k is lenient (best-effort, no exception); the contract is "never throws".
        assertNotNull(repo.bundleLookup("broken", "en", Args.Plural(1)))
    }

    @Test
    fun noActiveBundle_returnsNull() {
        assertNull(TranslationRepository().bundleLookup("welcome", "en", Args.None))
    }

    // Minimal JSON builder that escapes the value (avoids hand-escaping ICU braces in test strings).
    private fun JSONObjectOf(pair: Pair<String, String>): String =
        org.json.JSONObject().put(pair.first, pair.second).toString()
}
