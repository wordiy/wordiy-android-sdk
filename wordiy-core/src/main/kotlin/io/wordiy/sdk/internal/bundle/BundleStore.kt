package io.wordiy.sdk.internal.bundle

import org.json.JSONObject
import java.io.File

/** A bundle installed on disk: its version, its generation directory, and the locale tags it holds. */
internal data class InstalledBundle(
    val version: String,
    val dir: File,
    val localeTags: List<String>,
)

/** The active-pointer record persisted at `<root>/active.json`. */
internal data class ActivePointer(val generation: String, val version: String)

/**
 * On-disk bundle cache with crash-safe, atomic installs.
 *
 * Layout under [rootDir] (e.g. `context.filesDir/"wordiy"`):
 * ```
 * active.json            {"generation":"3","version":"1.3.6"}
 * bundles/
 *   3/                   the active generation
 *     meta.json          {"version":"1.3.6","installedAt":...}
 *     en.json, ar.json   per-locale files (raw bytes from the bundle ZIP)
 * ```
 *
 * The **single commit point** is the atomic rename of `active.json`. A crash before that leaves the
 * previously active generation fully intact, so the SDK keeps serving the last good bundle.
 *
 * Takes a plain [File] root (not a `Context`) so it is unit-testable on the JVM with a temp dir.
 */
internal class BundleStore(private val rootDir: File) {

    private val bundlesDir: File get() = File(rootDir, BUNDLES)
    private val activeFile: File get() = File(rootDir, ACTIVE)

    /** Version of the active bundle, or null if none is installed. */
    fun installedVersion(): String? = readActivePointer()?.version

    /** The active bundle, or null if none is installed (or the pointer dangles). */
    fun loadActive(): InstalledBundle? {
        val pointer = readActivePointer() ?: return null
        val dir = File(bundlesDir, pointer.generation)
        if (!dir.isDirectory) return null
        return InstalledBundle(pointer.version, dir, localeTagsIn(dir))
    }

    /**
     * Installs [localeFiles] (`tag -> raw json bytes`) as a new generation and atomically makes it
     * active. Supersedes and prunes prior generations. Returns the now-active bundle.
     */
    fun install(localeFiles: Map<String, ByteArray>, version: String): InstalledBundle {
        require(localeFiles.isNotEmpty()) { "Cannot install an empty bundle" }
        bundlesDir.mkdirs()

        val generation = nextGeneration()
        val genDir = File(bundlesDir, generation)
        val staging = File(bundlesDir, "$STAGING_PREFIX$generation")

        // 1) Write the full generation into a staging dir, then publish it by rename.
        staging.deleteRecursively()
        check(staging.mkdirs()) { "Could not create staging dir: $staging" }
        try {
            localeFiles.forEach { (tag, bytes) -> File(staging, "$tag$JSON").writeBytes(bytes) }
            File(staging, META).writeText(
                JSONObject()
                    .put("version", version)
                    .put("installedAt", System.currentTimeMillis())
                    .toString(),
            )
            genDir.deleteRecursively()
            publish(staging, genDir)
        } catch (t: Throwable) {
            staging.deleteRecursively()
            throw t
        }

        // 2) Flip the active pointer atomically — THE commit point.
        writeActivePointer(ActivePointer(generation, version))

        // 3) Best-effort prune of superseded generations + leftovers.
        prune(keep = generation)

        return InstalledBundle(version, genDir, localeTagsIn(genDir))
    }

    // --- internals ---

    private fun nextGeneration(): String {
        val max = bundlesDir
            .listFiles { f -> f.isDirectory && f.name.toIntOrNull() != null }
            ?.maxOfOrNull { it.name.toInt() }
            ?: 0
        return (max + 1).toString()
    }

    private fun localeTagsIn(dir: File): List<String> =
        dir.listFiles { f -> f.isFile && f.name.endsWith(JSON) && f.name != META }
            ?.map { it.name.removeSuffix(JSON) }
            ?.sorted()
            ?: emptyList()

    private fun readActivePointer(): ActivePointer? {
        if (!activeFile.isFile) return null
        return runCatching {
            val json = JSONObject(activeFile.readText())
            ActivePointer(json.getString("generation"), json.getString("version"))
        }.getOrNull()
    }

    private fun writeActivePointer(pointer: ActivePointer) {
        rootDir.mkdirs()
        val tmp = File(rootDir, "$ACTIVE$TMP")
        tmp.writeText(
            JSONObject().put("generation", pointer.generation).put("version", pointer.version).toString(),
        )
        publish(tmp, activeFile)
    }

    /** Atomically publish [from] as [to] via rename; falls back to copy+delete if rename fails. */
    private fun publish(from: File, to: File) {
        if (from.renameTo(to)) return
        // Fallback (e.g. target exists on a non-POSIX filesystem): replace, then rename/copy.
        if (to.isDirectory) to.deleteRecursively() else to.delete()
        if (from.renameTo(to)) return
        if (from.isDirectory) from.copyRecursively(to, overwrite = true) else from.copyTo(to, overwrite = true)
        from.deleteRecursively()
    }

    private fun prune(keep: String) {
        bundlesDir.listFiles()?.forEach { f ->
            if (!(f.isDirectory && f.name == keep)) f.deleteRecursively()
        }
        File(rootDir, "$ACTIVE$TMP").delete()
    }

    private companion object {
        const val BUNDLES = "bundles"
        const val ACTIVE = "active.json"
        const val META = "meta.json"
        const val JSON = ".json"
        const val TMP = ".tmp"
        const val STAGING_PREFIX = ".staging-"
    }
}
