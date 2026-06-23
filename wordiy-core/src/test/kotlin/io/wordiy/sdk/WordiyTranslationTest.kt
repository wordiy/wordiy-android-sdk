package io.wordiy.sdk

import android.content.Context
import io.wordiy.sdk.internal.bundle.BundleStore
import io.wordiy.sdk.internal.bundle.InstalledBundle
import io.wordiy.sdk.internal.ota.CheckResponse
import io.wordiy.sdk.internal.ota.OtaClient
import io.wordiy.sdk.internal.ota.UpdateCoordinator
import io.wordiy.sdk.internal.settings.Settings
import io.wordiy.sdk.internal.translations.ResourceFallback
import io.wordiy.sdk.internal.translations.TranslationRepository
import io.wordiy.sdk.internal.bundle.ZipBundleExtractor
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.mockito.Mockito
import java.io.ByteArrayInputStream
import java.io.File
import java.io.InputStream
import java.util.Locale

class WordiyTranslationTest {

    @get:Rule
    val tmp = TemporaryFolder()

    @After
    fun tearDown() = Wordiy.resetForTesting()

    private fun configureWith(repo: TranslationRepository, fallback: ResourceFallback) {
        val ctx = Mockito.mock(Context::class.java)
        val store = BundleStore(tmp.newFolder())
        val noopCoordinator = UpdateCoordinator(
            client = object : OtaClient {
                override suspend fun check(reportedVersion: String) = CheckResponse(false, null)
                override suspend fun download(url: String): InputStream = ByteArrayInputStream(ByteArray(0))
            },
            extractor = ZipBundleExtractor(),
            store = store,
            reportedVersion = { "1.0.0" },
        )
        val settings = Settings(File(tmp.newFolder(), "settings.json"))
        Wordiy.configureInternal(ctx, WordiyConfig("k", "1.0.0"), store, repo, fallback, settings, noopCoordinator)
    }

    @Test
    fun t_prefersBundle_thenResourceFallback_thenNull() {
        val dir = tmp.newFolder("gen")
        File(dir, "en.json").writeText("""{"welcome":"Welcome to Wordiy"}""")
        val repo = TranslationRepository().apply { setActive(InstalledBundle("1.0.0", dir, listOf("en"))) }
        val fallback = ResourceFallback { key, _, _ -> if (key == "from_res") "From strings.xml" else null }

        configureWith(repo, fallback)

        assertEquals("Welcome to Wordiy", Wordiy.t("welcome", Locale.ENGLISH))     // OTA bundle hit
        assertEquals("From strings.xml", Wordiy.t("from_res", Locale.ENGLISH))     // bundle miss -> fallback
        assertNull(Wordiy.t("absent", Locale.ENGLISH))                              // miss both
    }

    @Test
    fun t_beforeConfigure_returnsNull_neverThrows() {
        assertNull(Wordiy.t("anything"))
    }
}
