package io.wordiy.sdk

import android.content.Context
import io.wordiy.sdk.internal.bundle.BundleStore
import io.wordiy.sdk.internal.bundle.ZipBundleExtractor
import io.wordiy.sdk.internal.maxVersion
import io.wordiy.sdk.internal.ota.OkHttpOtaClient
import io.wordiy.sdk.internal.ota.UpdateCoordinator
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import java.io.File

/**
 * The Wordiy SDK entry point.
 *
 * Configure once early (e.g. `Application.onCreate`); it does no network I/O. Trigger OTA updates
 * with [checkForUpdates] (app-controlled) and observe progress via [updateStatus]. Translation
 * lookup, locale management, and view integration arrive in later phases.
 */
object Wordiy {

    @Volatile private var appContext: Context? = null
    @Volatile private var config: WordiyConfig? = null
    @Volatile private var store: BundleStore? = null
    @Volatile private var coordinator: UpdateCoordinator? = null

    private val sharedHttpClient by lazy { OkHttpClient() }
    private val statusFlow = MutableSharedFlow<UpdateStatus>(
        replay = 1,
        extraBufferCapacity = 8,
        onBufferOverflow = BufferOverflow.DROP_OLDEST,
    )
    private val callbackScope by lazy { CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate) }

    /** True once [configure] has been called. */
    val isConfigured: Boolean get() = config != null

    /**
     * Configures the SDK. Stores the application context + [config] and wires the OTA pipeline.
     * Does **no** network I/O. Idempotent. Call early (Application.onCreate).
     */
    fun configure(context: Context, config: WordiyConfig) {
        val appCtx = context.applicationContext
        val bundleStore = BundleStore(File(appCtx.filesDir, BUNDLE_DIR))
        val otaClient = OkHttpOtaClient(
            client = sharedHttpClient,
            apiKey = config.apiKey,
            environment = config.environment.wireValue,
        )
        configureInternal(
            context = appCtx,
            config = config,
            store = bundleStore,
            coordinator = UpdateCoordinator(
                client = otaClient,
                extractor = ZipBundleExtractor(),
                store = bundleStore,
                reportedVersion = { reportedVersion },
                onStatus = { statusFlow.tryEmit(it) },
            ),
        )
    }

    /** Version of the currently installed OTA bundle, or null if none is installed. */
    val installedVersion: String? get() = store?.installedVersion()

    /**
     * The version reported to the server as `current_version`: the higher of the app baseline
     * ([WordiyConfig.currentVersion]) and the installed bundle ([installedVersion]).
     *
     * @throws WordiyException.NotConfigured if accessed before [configure].
     */
    val reportedVersion: String
        get() {
            val baseline = (config ?: throw WordiyException.NotConfigured).currentVersion
            val installed = installedVersion ?: return baseline
            return maxVersion(baseline, installed)
        }

    /**
     * Checks for a newer bundle and, if available, downloads/extracts/atomically installs it.
     * Returns true if a new bundle was installed, false if already up to date. A failure leaves the
     * previously installed bundle intact and never crashes.
     *
     * @throws WordiyException on any failure (incl. [WordiyException.NotConfigured]).
     */
    suspend fun checkForUpdates(): Boolean =
        (coordinator ?: throw WordiyException.NotConfigured).checkForUpdates()

    /** Java/non-coroutine variant of [checkForUpdates]. The callback is invoked on the main thread. */
    fun checkForUpdates(callback: ResultCallback<Boolean>) {
        callbackScope.launch { callback.onResult(runCatching { checkForUpdates() }) }
    }

    /** Reactive OTA progress/result. */
    val updateStatus: Flow<UpdateStatus> get() = statusFlow.asSharedFlow()

    // --- internal ---

    internal fun requireConfig(): WordiyConfig = config ?: throw WordiyException.NotConfigured

    /** Wiring seam shared by [configure] and tests (which inject a coordinator/store directly). */
    internal fun configureInternal(
        context: Context,
        config: WordiyConfig,
        store: BundleStore,
        coordinator: UpdateCoordinator,
    ) {
        this.appContext = context
        this.config = config
        this.store = store
        this.coordinator = coordinator
    }

    /** Resets singleton state. Test-only (the object persists across tests). */
    internal fun resetForTesting() {
        appContext = null
        config = null
        store = null
        coordinator = null
    }

    private const val BUNDLE_DIR = "wordiy"
}
