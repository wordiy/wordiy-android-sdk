package io.wordiy.sdk.internal.bundle

import io.wordiy.sdk.WordiyException
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.util.zip.ZipException
import java.util.zip.ZipInputStream

/** Extracts a bundle ZIP into `localeTag -> raw json bytes`. */
internal interface BundleExtractor {
    /**
     * Reads [zip] (e.g. the download response stream) into a map of `localeTag -> json bytes`.
     * Accepts only top-level `*.json` entries; applies zip-slip and zip-bomb guards. Consumes and
     * closes [zip].
     *
     * @throws WordiyException.UnzipFailed on a corrupt archive or a guard violation.
     * @throws WordiyException.InvalidBundle if the archive contains no `*.json` entries.
     */
    fun extract(zip: InputStream): Map<String, ByteArray>
}

/**
 * [BundleExtractor] backed by [ZipInputStream] (no third-party ZIP dependency).
 *
 * Guards (independent of any checksum — see ARCHITECTURE §6):
 * - **zip-slip:** rejects entries that are absolute or contain a path separator / `..`.
 * - **zip-bomb:** caps each entry's uncompressed size and the running total, enforced *while reading*
 *   (the declared entry size is never trusted).
 */
internal class ZipBundleExtractor(
    private val maxEntryBytes: Long = DEFAULT_MAX_ENTRY_BYTES,
    private val maxTotalBytes: Long = DEFAULT_MAX_TOTAL_BYTES,
) : BundleExtractor {

    override fun extract(zip: InputStream): Map<String, ByteArray> {
        val result = LinkedHashMap<String, ByteArray>()
        var total = 0L
        try {
            ZipInputStream(zip).use { zis ->
                var entry = zis.nextEntry
                while (entry != null) {
                    val name = entry.name
                    when {
                        entry.isDirectory -> Unit
                        isUnsafe(name) ->
                            throw WordiyException.UnzipFailed("unsafe entry path: $name")
                        !name.endsWith(JSON, ignoreCase = true) -> Unit // skip non-json
                        else -> {
                            val cap = minOf(maxEntryBytes, maxTotalBytes - total)
                            val bytes = readCapped(zis, name, cap)
                            total += bytes.size
                            result[name.substring(0, name.length - JSON.length)] = bytes
                        }
                    }
                    zis.closeEntry()
                    entry = zis.nextEntry
                }
            }
        } catch (e: WordiyException) {
            throw e
        } catch (e: ZipException) {
            throw WordiyException.UnzipFailed(e.message ?: "invalid zip archive")
        } catch (e: Exception) {
            throw WordiyException.UnzipFailed(e.message ?: "extraction failed")
        }
        if (result.isEmpty()) throw WordiyException.InvalidBundle
        return result
    }

    private fun isUnsafe(name: String): Boolean =
        name.startsWith("/") || name.startsWith("\\") ||
            name.contains("..") || name.contains('/') || name.contains('\\')

    private fun readCapped(input: InputStream, name: String, cap: Long): ByteArray {
        val out = ByteArrayOutputStream()
        val buffer = ByteArray(BUFFER_SIZE)
        var count = 0L
        while (true) {
            val read = input.read(buffer)
            if (read < 0) break
            count += read
            if (count > cap) {
                throw WordiyException.UnzipFailed("entry exceeds size cap ($cap bytes): $name")
            }
            out.write(buffer, 0, read)
        }
        return out.toByteArray()
    }

    private companion object {
        const val JSON = ".json"
        const val BUFFER_SIZE = 8 * 1024
        const val DEFAULT_MAX_ENTRY_BYTES = 32L * 1024 * 1024 // 32 MB
        const val DEFAULT_MAX_TOTAL_BYTES = 64L * 1024 * 1024 // 64 MB
    }
}
