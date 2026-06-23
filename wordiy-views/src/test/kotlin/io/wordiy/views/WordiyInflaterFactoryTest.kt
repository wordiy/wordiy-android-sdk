package io.wordiy.views

import android.content.Context
import android.view.LayoutInflater
import android.widget.LinearLayout
import android.widget.TextView
import io.wordiy.sdk.Wordiy
import io.wordiy.sdk.WordiyConfig
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class WordiyInflaterFactoryTest {

    private lateinit var app: Context

    @Before
    fun setUp() {
        app = RuntimeEnvironment.getApplication()
    }

    @After
    fun tearDown() = Wordiy.resetForTesting()

    private fun seedBundle(vararg locales: Pair<String, String>) {
        val gen = File(app.filesDir, "wordiy/bundles/1").apply { mkdirs() }
        locales.forEach { (tag, json) -> File(gen, "$tag.json").writeText(json) }
        File(gen, "meta.json").writeText("""{"version":"1.0.0"}""")
        File(app.filesDir, "wordiy/active.json").writeText("""{"generation":"1","version":"1.0.0"}""")
        Wordiy.configure(app, WordiyConfig("k", "1.0.0"))
    }

    @Test
    fun getSystemService_returnsInflaterWithWordiyFactory() {
        Wordiy.configure(app, WordiyConfig("k", "1.0.0"))
        val wrapped = Wordiy.wrap(app)
        val inflater = wrapped.getSystemService(Context.LAYOUT_INFLATER_SERVICE) as LayoutInflater
        assertTrue(inflater.factory2 is WordiyInflaterFactory)
    }

    @Test
    fun inflation_appliesOtaValue_andTagsView() {
        seedBundle("en" to """{"ok":"Wordiy OK"}""")
        val wrapped = Wordiy.wrap(app)
        val attrs = Robolectric.buildAttributeSet()
            .addAttribute(android.R.attr.text, "@android:string/ok") // entry name "ok"
            .build()

        val factory = WordiyInflaterFactory(null, null) // no delegate -> manual fallback creates the view
        val view = factory.onCreateView(null, "TextView", wrapped, attrs)

        assertTrue(view is TextView)
        assertEquals("Wordiy OK", (view as TextView).text)
        assertEquals(android.R.string.ok, view.getTag(R.id.wordiy_text_res_id))
    }

    @Test
    fun retranslate_reappliesAfterBundleChange() {
        seedBundle("en" to """{"ok":"Wordiy OK"}""")
        val wrapped = Wordiy.wrap(app)
        val tv = TextView(wrapped).apply {
            text = "stale"
            setTag(R.id.wordiy_text_res_id, android.R.string.ok)
        }

        Wordiy.retranslate(tv)

        assertEquals("Wordiy OK", tv.text)
    }

    @Test
    fun retranslate_walksViewGroupChildren() {
        seedBundle("en" to """{"ok":"Wordiy OK"}""")
        val wrapped = Wordiy.wrap(app)
        val child = TextView(wrapped).apply { setTag(R.id.wordiy_text_res_id, android.R.string.ok) }
        val group = LinearLayout(wrapped).apply { addView(child) }

        Wordiy.retranslate(group)

        assertEquals("Wordiy OK", child.text)
    }
}
