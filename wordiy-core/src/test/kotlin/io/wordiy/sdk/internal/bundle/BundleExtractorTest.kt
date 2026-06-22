package io.wordiy.sdk.internal.bundle

import io.wordiy.sdk.WordiyException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class BundleExtractorTest {

    private fun zipOf(vararg entries: Pair<String, ByteArray>): InputStream {
        val baos = ByteArrayOutputStream()
        ZipOutputStream(baos).use { zos ->
            for ((name, bytes) in entries) {
                zos.putNextEntry(ZipEntry(name))
                zos.write(bytes)
                zos.closeEntry()
            }
        }
        return ByteArrayInputStream(baos.toByteArray())
    }

    private fun e(name: String, content: String) = name to content.toByteArray()

    @Test
    fun extracts_topLevelJsonEntries() {
        val out = ZipBundleExtractor().extract(
            zipOf(e("en.json", """{"k":"hi"}"""), e("ar.json", """{"k":"مرحبا"}""")),
        )

        assertEquals(setOf("en", "ar"), out.keys)
        assertEquals("""{"k":"hi"}""", String(out.getValue("en")))
        assertEquals("""{"k":"مرحبا"}""", String(out.getValue("ar")))
    }

    @Test
    fun skips_nonJsonEntries_butKeepsJson() {
        val out = ZipBundleExtractor().extract(
            zipOf(e("en.json", "{}"), e("README.txt", "ignore me")),
        )

        assertEquals(setOf("en"), out.keys)
    }

    @Test
    fun rejects_pathTraversalEntry() {
        assertThrows(WordiyException.UnzipFailed::class.java) {
            ZipBundleExtractor().extract(zipOf(e("../evil.json", "{}")))
        }
    }

    @Test
    fun rejects_nestedEntry() {
        assertThrows(WordiyException.UnzipFailed::class.java) {
            ZipBundleExtractor().extract(zipOf(e("nested/en.json", "{}")))
        }
    }

    @Test
    fun rejects_entryOverPerEntryCap() {
        val extractor = ZipBundleExtractor(maxEntryBytes = 8)
        assertThrows(WordiyException.UnzipFailed::class.java) {
            extractor.extract(zipOf(e("en.json", "0123456789"))) // 10 bytes > 8
        }
    }

    @Test
    fun rejects_bundleOverTotalCap() {
        val extractor = ZipBundleExtractor(maxTotalBytes = 10)
        assertThrows(WordiyException.UnzipFailed::class.java) {
            extractor.extract(zipOf(e("en.json", "01234567"), e("ar.json", "01234567"))) // 8 + 8 > 10
        }
    }

    @Test
    fun noJsonEntries_throwsInvalidBundle() {
        assertThrows(WordiyException.InvalidBundle::class.java) {
            ZipBundleExtractor().extract(zipOf(e("notes.txt", "nothing here")))
        }
    }

    @Test
    fun garbageInput_throwsWordiyException_notRawException() {
        // Not a valid ZIP — must surface as a typed WordiyException, never an unmapped crash.
        assertThrows(WordiyException::class.java) {
            ZipBundleExtractor().extract(ByteArrayInputStream("definitely not a zip".toByteArray()))
        }
    }
}
