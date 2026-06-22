package io.wordiy.sdk

import android.content.Context
import io.wordiy.sdk.internal.maxVersion

/**
 * The Wordiy SDK entry point.
 *
 * Configure once early (e.g. `Application.onCreate`); it does no network I/O. Translation lookup,
 * OTA updates, locale management, and reactivity are added in later phases.
 *
 * Phase 1 implements configuration + version reporting only.
 */
object Wordiy {

    @Volatile private var appContext: Context? = null
    @Volatile private var config: WordiyConfig? = null

    /** True once [configure] has been called. */
    val isConfigured: Boolean get() = config != null

    /**
     * Configures the SDK. Stores the application context + [config]. Does **no** network I/O.
     * Idempotent — calling again reconfigures. Call early (Application.onCreate).
     *
     * Phase 5+ will also load the cached bundle and persisted locale here.
     */
    fun configure(context: Context, config: WordiyConfig) {
        this.appContext = context.applicationContext
        this.config = config
    }

    /**
     * Version of the currently installed OTA bundle, or null if none is installed.
     *
     * Phase 1 stub — always null until the storage layer lands (Phase 2/5).
     */
    val installedVersion: String? get() = null

    /**
     * The version reported to the server as `current_version`: the higher of the app baseline
     * ([WordiyConfig.currentVersion]) and the installed bundle ([installedVersion]). Reporting the
     * higher value prevents re-downloading an already-applied bundle, while letting a newer app
     * build supersede a stale cached bundle.
     *
     * @throws WordiyException.NotConfigured if accessed before [configure].
     */
    val reportedVersion: String
        get() {
            val baseline = (config ?: throw WordiyException.NotConfigured).currentVersion
            val installed = installedVersion ?: return baseline
            return maxVersion(baseline, installed)
        }

    // --- internal ---

    internal fun requireConfig(): WordiyConfig = config ?: throw WordiyException.NotConfigured

    /** Resets singleton state. Test-only (the object persists across tests). */
    internal fun resetForTesting() {
        appContext = null
        config = null
    }
}
