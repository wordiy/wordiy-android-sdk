package io.wordiy.sdk.internal.translations

import io.wordiy.sdk.internal.Args
import io.wordiy.sdk.internal.bundle.InstalledBundle
import org.junit.Assert.assertEquals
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
    fun positionalArguments_areFormatted() {
        // printf positional args, exactly as native getString(id, a, b) supplies them.
        val repo = repoWith("en" to """{"greeting":"Hello, %s! Welcome back %s"}""")
        assertEquals(
            "Hello, Sara! Welcome back Ahmad",
            repo.bundleLookup("greeting", "en", Args.Indexed(listOf("Sara", "Ahmad"))),
        )
    }

    @Test
    fun englishPlural_selectsCldrCategory() {
        val repo = repoWith("en" to """{"items":{"one":"%d item","other":"%d items"}}""")
        assertEquals("1 item", repo.bundleLookup("items", "en", Args.Plural(1, listOf(1))))
        assertEquals("5 items", repo.bundleLookup("items", "en", Args.Plural(5, listOf(5))))
    }

    @Test
    fun arabicPlural_selectsRicherCldrCategories() {
        val repo = repoWith(
            "ar" to """{"items":{"zero":"صفر","one":"واحد","two":"اثنان","few":"قليل","many":"كثير","other":"آخر"}}""",
        )
        assertEquals("صفر", repo.bundleLookup("items", "ar", Args.Plural(0)))
        assertEquals("واحد", repo.bundleLookup("items", "ar", Args.Plural(1)))
        assertEquals("اثنان", repo.bundleLookup("items", "ar", Args.Plural(2)))
        assertEquals("قليل", repo.bundleLookup("items", "ar", Args.Plural(3)))  // few: 3-10
        assertEquals("كثير", repo.bundleLookup("items", "ar", Args.Plural(11))) // many: 11-99
    }

    @Test
    fun plural_missingSelectedCategory_fallsBackToOther() {
        // English bundle ships only one/other; a count selecting another category uses "other".
        val repo = repoWith("en" to """{"items":{"one":"%d item","other":"%d items"}}""")
        assertEquals("0 items", repo.bundleLookup("items", "en", Args.Plural(0, listOf(0))))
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
    fun malformedFormat_neverThrows_returnsRawPattern() {
        // %d with a String arg would make String.format throw; the contract is "never throws".
        val repo = repoWith("en" to """{"broken":"%d items"}""")
        assertEquals("%d items", repo.bundleLookup("broken", "en", Args.Indexed(listOf("x"))))
    }

    @Test
    fun noActiveBundle_returnsNull() {
        assertNull(TranslationRepository().bundleLookup("welcome", "en", Args.None))
    }
}
