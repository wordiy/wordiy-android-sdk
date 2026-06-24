package io.wordiy.views

import android.content.Context
import io.wordiy.sdk.Wordiy
import io.wordiy.sdk.WordiyConfig
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class WordiyViewsTest {

    private lateinit var app: Context

    @Before
    fun setUp() {
        app = RuntimeEnvironment.getApplication()
    }

    @After
    fun tearDown() = Wordiy.resetForTesting()

    /** Seeds an installed OTA bundle on disk in the known on-disk format (no network/internal API). */
    private fun seedBundle(vararg locales: Pair<String, String>) {
        val gen = File(app.filesDir, "wordiy/bundles/1").apply { mkdirs() }
        locales.forEach { (tag, json) -> File(gen, "$tag.json").writeText(json) }
        File(gen, "meta.json").writeText("""{"version":"1.0.0"}""")
        File(app.filesDir, "wordiy/active.json").writeText("""{"generation":"1","version":"1.0.0"}""")
    }

    private fun configure() = Wordiy.configure(app, WordiyConfig("k", "1.0.0"))

    @Test
    fun wrap_beforeConfigure_returnsBaseUnchanged() {
        assertSame(app, Wordiy.wrap(app)) // lenient: not configured
    }

    @Test
    fun wrap_isIdempotent() {
        configure()
        val wrapped = Wordiy.wrap(app)
        assertTrue(wrapped is WordiyContextWrapper)
        assertSame(wrapped, Wordiy.wrap(wrapped)) // wrapping a wrapped context returns it
    }

    @Test
    fun getString_returnsOtaValue_whenKeyInBundle() {
        // android.R.string.ok has entry name "ok" — put "ok" in the OTA bundle.
        seedBundle("en" to """{"ok":"Wordiy OK","cancel":"Wordiy Cancel"}""")
        configure()

        val res = Wordiy.wrap(app).resources
        assertEquals("Wordiy OK", res.getString(android.R.string.ok))
        assertEquals("Wordiy Cancel", res.getString(android.R.string.cancel))
    }

    @Test
    fun getString_fallsBackToBundled_whenKeyMissing() {
        seedBundle("en" to """{"ok":"Wordiy OK"}""") // no "cancel" in bundle
        configure()

        val res = Wordiy.wrap(app).resources
        // Falls through to the framework value (whatever Android ships for android.R.string.cancel).
        val frameworkCancel = app.resources.getString(android.R.string.cancel)
        assertEquals(frameworkCancel, res.getString(android.R.string.cancel))
        assertNotNull(frameworkCancel)
    }

    @Test
    fun getResources_isWordiyResources() {
        configure()
        assertTrue(Wordiy.wrap(app).resources is WordiyResources)
    }

    /**
     * Regression: AppCompat's delegate applies its night-mode/locale config by calling
     * [android.content.Context.createConfigurationContext] on the base we hand it. That derives a
     * fresh plain Resources and would drop our [WordiyResources], so `getString` fell back to the
     * bundled value. The wrapper must re-wrap configuration contexts so OTA survives the chain.
     */
    @Test
    fun createConfigurationContext_keepsWordiyResources_andServesOta() {
        seedBundle("en" to """{"ok":"Wordiy OK"}""")
        configure()

        val wrapped = Wordiy.wrap(app)
        val derived = wrapped.createConfigurationContext(wrapped.resources.configuration)

        assertTrue(derived.resources is WordiyResources)
        assertEquals("Wordiy OK", derived.resources.getString(android.R.string.ok))
        assertEquals("Wordiy OK", derived.getString(android.R.string.ok))
    }
}
