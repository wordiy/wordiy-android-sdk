package io.wordiy.sdk.internal.bundle

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class BundleStoreTest {

    @get:Rule
    val tmp = TemporaryFolder()

    private fun newRoot(name: String = "wordiy") = tmp.newFolder(name)

    private fun bundle(vararg locales: Pair<String, String>): Map<String, ByteArray> =
        locales.associate { (tag, json) -> tag to json.toByteArray() }

    @Test
    fun install_writesGenerationAndFlipsActivePointer() {
        val root = newRoot()
        val store = BundleStore(root)

        val installed = store.install(
            bundle("en" to """{"k":"hi"}""", "ar" to """{"k":"مرحبا"}"""),
            version = "1.3.6",
        )

        assertEquals("1.3.6", installed.version)
        assertEquals(listOf("ar", "en"), installed.localeTags)
        assertEquals("1.3.6", store.installedVersion())

        val active = store.loadActive()!!
        assertEquals("1.3.6", active.version)
        assertTrue(File(active.dir, "en.json").exists())
        assertTrue(File(active.dir, "ar.json").exists())
        assertTrue(File(active.dir, "meta.json").exists())
    }

    @Test
    fun loadActive_isNull_whenNothingInstalled() {
        assertNull(BundleStore(newRoot("a")).loadActive())
        assertNull(BundleStore(newRoot("b")).installedVersion())
    }

    @Test
    fun secondInstall_supersedesAndPrunesOldGeneration() {
        val root = newRoot()
        val store = BundleStore(root)

        store.install(bundle("en" to "{}"), version = "1.0.0")
        val second = store.install(bundle("en" to "{}", "fr" to "{}"), version = "1.1.0")

        assertEquals("1.1.0", store.installedVersion())
        assertEquals(listOf("en", "fr"), second.localeTags)

        val generations = File(root, "bundles").listFiles { f -> f.isDirectory }!!
        assertEquals(1, generations.size)
        assertEquals(second.dir.name, generations.single().name)
    }

    @Test
    fun crashSafety_halfWrittenGenerationDoesNotChangeActiveBundle() {
        val root = newRoot()
        val store = BundleStore(root)
        store.install(bundle("en" to """{"k":"v1"}"""), version = "1.0.0")
        val activeBefore = store.loadActive()!!

        // Simulate a crashed install: a fully written next generation, but active.json NOT flipped.
        val crashed = File(root, "bundles/999").apply { mkdirs() }
        File(crashed, "en.json").writeText("""{"k":"v2"}""")
        File(crashed, "meta.json").writeText("""{"version":"2.0.0"}""")

        // The active bundle is unchanged — the pointer still names the previous good generation.
        assertEquals("1.0.0", store.installedVersion())
        assertEquals(activeBefore.dir.name, store.loadActive()!!.dir.name)
    }

    @Test
    fun loadActive_isNull_whenPointerDangles() {
        val root = newRoot()
        val store = BundleStore(root)
        store.install(bundle("en" to "{}"), version = "1.0.0")

        File(root, "bundles").deleteRecursively() // pointer now references a missing generation

        assertNull(store.loadActive())
    }

    @Test
    fun install_emptyBundle_throws() {
        assertThrows(IllegalArgumentException::class.java) {
            BundleStore(newRoot()).install(emptyMap(), version = "1.0.0")
        }
    }
}
