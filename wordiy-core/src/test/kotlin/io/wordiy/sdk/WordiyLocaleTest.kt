package io.wordiy.sdk

import android.content.Context
import io.wordiy.sdk.internal.bundle.BundleStore
import io.wordiy.sdk.internal.bundle.InstalledBundle
import io.wordiy.sdk.internal.bundle.ZipBundleExtractor
import io.wordiy.sdk.internal.ota.CheckResponse
import io.wordiy.sdk.internal.ota.OtaClient
import io.wordiy.sdk.internal.ota.UpdateCoordinator
import io.wordiy.sdk.internal.settings.Settings
import io.wordiy.sdk.internal.translations.ResourceFallback
import io.wordiy.sdk.internal.translations.TranslationRepository
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.mockito.Mockito
import java.io.ByteArrayInputStream
import java.io.File
import java.io.InputStream
import java.util.Locale

class WordiyLocaleTest {

    @get:Rule
    val tmp = TemporaryFolder()

    @After
    fun tearDown() = Wordiy.resetForTesting()

    private val noResources = ResourceFallback { _, _, _ -> null }

    private fun bundleDir(vararg locales: Pair<String, String>): File {
        val dir = tmp.newFolder()
        locales.forEach { (tag, json) -> File(dir, "$tag.json").writeText(json) }
        return dir
    }

    private fun noopCoordinator(store: BundleStore) = UpdateCoordinator(
        client = object : OtaClient {
            override suspend fun check(reportedVersion: String) = CheckResponse(false, null)
            override suspend fun download(url: String): InputStream = ByteArrayInputStream(ByteArray(0))
        },
        extractor = ZipBundleExtractor(),
        store = store,
        reportedVersion = { "1.0.0" },
    )

    private fun configure(
        repo: TranslationRepository,
        config: WordiyConfig = WordiyConfig("k", "1.0.0"),
        settings: Settings = Settings(File(tmp.newFolder(), "settings.json")),
    ) {
        val store = BundleStore(tmp.newFolder())
        Wordiy.configureInternal(
            Mockito.mock(Context::class.java), config, store, repo, noResources, settings, noopCoordinator(store),
        )
    }

    @Test
    fun setLocale_flipsLookupInstantly() {
        val repo = TranslationRepository().apply {
            setActive(
                InstalledBundle(
                    "1.0.0",
                    bundleDir("en" to """{"welcome":"Welcome"}""", "ar" to """{"welcome":"أهلاً"}"""),
                    listOf("en", "ar"),
                ),
            )
        }
        configure(repo)

        Wordiy.setLocale("en")
        assertEquals("Welcome", Wordiy.t("welcome"))
        Wordiy.setLocale("ar")
        assertEquals("أهلاً", Wordiy.t("welcome"))
        assertEquals(Locale.forLanguageTag("ar"), Wordiy.currentLocale)
    }

    @Test
    fun setLocale_notifiesListener_onlyOnRealChange() {
        configure(TranslationRepository())
        var count = 0
        Wordiy.addOnChangeListener { count++ }

        Wordiy.setLocale("ar")
        Wordiy.setLocale("ar") // no-op (same locale)
        Wordiy.setLocale("en")

        assertEquals(2, count)
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun changes_flowEmitsOnLocaleSwitch() = runTest {
        configure(TranslationRepository())
        val received = mutableListOf<Unit>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            Wordiy.changes.collect { received.add(Unit) }
        }

        Wordiy.setLocale("ar")
        runCurrent()

        assertEquals(1, received.size)
    }

    @Test
    fun availableLocales_reflectActiveBundle() {
        val repo = TranslationRepository().apply {
            setActive(InstalledBundle("1.0.0", bundleDir("en" to "{}", "ar" to "{}"), listOf("en", "ar")))
        }
        configure(repo)

        assertEquals(
            listOf(Locale.forLanguageTag("en"), Locale.forLanguageTag("ar")),
            Wordiy.availableLocales(),
        )
    }

    @Test
    fun configure_restoresPersistedLocale() {
        // Pre-write a persisted selection at <filesDir>/wordiy/settings.json.
        val filesDir = tmp.newFolder("files")
        val wordiyDir = File(filesDir, "wordiy").apply { mkdirs() }
        Settings(File(wordiyDir, "settings.json")).writeSelectedLocaleTag("ar")

        val ctx = Mockito.mock(Context::class.java)
        Mockito.`when`(ctx.applicationContext).thenReturn(ctx)
        Mockito.`when`(ctx.filesDir).thenReturn(filesDir)
        Mockito.`when`(ctx.packageName).thenReturn("io.wordiy.demo")

        Wordiy.configure(ctx, WordiyConfig("k", "1.0.0")) // real wiring restores the persisted locale

        assertEquals(Locale.forLanguageTag("ar"), Wordiy.selectedLocale)
    }
}
