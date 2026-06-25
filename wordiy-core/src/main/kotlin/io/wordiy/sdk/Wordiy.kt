package io.wordiy.sdk

import android.content.Context
import androidx.annotation.RestrictTo
import io.wordiy.sdk.internal.Args
import io.wordiy.sdk.internal.bundle.BundleStore
import io.wordiy.sdk.internal.bundle.ZipBundleExtractor
import io.wordiy.sdk.internal.maxVersion
import io.wordiy.sdk.internal.ota.OkHttpOtaClient
import io.wordiy.sdk.internal.ota.UpdateCoordinator
import io.wordiy.sdk.internal.settings.Settings
import io.wordiy.sdk.internal.translations.AndroidResourceFallback
import io.wordiy.sdk.internal.translations.ResourceFallback
import io.wordiy.sdk.internal.translations.TranslationRepository
import java.util.concurrent.CopyOnWriteArrayList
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
import java.util.Locale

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
    @Volatile private var repository: TranslationRepository? = null
    @Volatile private var resourceFallback: ResourceFallback? = null
    @Volatile private var settings: Settings? = null
    @Volatile private var selectedLocaleValue: Locale? = null

    private val sharedHttpClient by lazy { OkHttpClient() }
    private val statusFlow = MutableSharedFlow<UpdateStatus>(
        replay = 1,
        extraBufferCapacity = 8,
        onBufferOverflow = BufferOverflow.DROP_OLDEST,
    )
    private val changesFlow = MutableSharedFlow<Unit>(extraBufferCapacity = 1, onBufferOverflow = BufferOverflow.DROP_OLDEST)
    private val changeListeners = CopyOnWriteArrayList<OnChangeListener>()
    private val callbackScope by lazy { CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate) }

    /** True once [configure] has been called. */
    val isConfigured: Boolean get() = config != null

    /**
     * Configures the SDK. Stores the application context + [config] and wires the OTA pipeline.
     * Does **no** network I/O. Idempotent. Call early (Application.onCreate).
     */
    fun configure(context: Context, config: WordiyConfig) {
        val appCtx = context.applicationContext
        val wordiyDir = File(appCtx.filesDir, BUNDLE_DIR)
        val bundleStore = BundleStore(wordiyDir)
        val repo = TranslationRepository()
        val settingsStore = Settings(File(wordiyDir, SETTINGS_FILE))
        val otaClient = OkHttpOtaClient(
            client = sharedHttpClient,
            apiKey = config.apiKey,
            environment = config.environment.wireValue,
        )
        configureInternal(
            context = appCtx,
            config = config,
            store = bundleStore,
            repository = repo,
            resourceFallback = AndroidResourceFallback(appCtx),
            settings = settingsStore,
            coordinator = UpdateCoordinator(
                client = otaClient,
                extractor = ZipBundleExtractor(),
                store = bundleStore,
                reportedVersion = { reportedVersion },
                onStatus = { statusFlow.tryEmit(it) },
                onInstalled = { repo.setActive(it); notifyTranslationsChanged() },
            ),
        )
        if (config.persistLocaleSelection) {
            selectedLocaleValue = settingsStore.readSelectedLocaleTag()?.let(Locale::forLanguageTag)
        }
        repo.setActive(bundleStore.loadActive()) // serve the cached bundle immediately (offline)
    }

    /**
     * Translates [key] for the current locale, returning the rendered string or null if absent in
     * both the OTA bundle and the app's `strings.xml`. Synchronous, main-safe, and never throws.
     */
    fun t(key: String): String? = lookup(key, currentLocaleTag(), Args.None)

    /** [t] with positional printf arguments, e.g. `t("greeting", "Sara")` for `"Hello, %s"`. */
    fun t(key: String, vararg formatArgs: Any?): String? =
        lookup(key, currentLocaleTag(), Args.Indexed(formatArgs.asList()))

    /** [t] with an explicit locale and positional printf arguments (does not change the active locale). */
    fun t(key: String, locale: Locale, vararg formatArgs: Any?): String? =
        lookup(
            key,
            locale.toLanguageTag(),
            if (formatArgs.isEmpty()) Args.None else Args.Indexed(formatArgs.asList()),
        )

    /**
     * Plural translation: selects the CLDR category for [quantity] in the current locale and formats
     * the chosen variant with [formatArgs]. As with Android's `getQuantityString`, pass the count in
     * [formatArgs] too if the pattern interpolates it (e.g. `tPlural("cart_item_count", n, n)`).
     */
    fun tPlural(key: String, quantity: Int, vararg formatArgs: Any?): String? =
        lookup(key, currentLocaleTag(), Args.Plural(quantity, formatArgs.asList()))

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

    // --- locale ---

    /** The explicitly selected locale, or null when following the system locale. */
    val selectedLocale: Locale? get() = selectedLocaleValue

    /** The resolved active locale: [selectedLocale] if set, otherwise the system default. */
    val currentLocale: Locale get() = selectedLocaleValue ?: Locale.getDefault()

    /** Locales available in the active OTA bundle. */
    fun availableLocales(): List<Locale> =
        repository?.availableLocaleTags()?.map(Locale::forLanguageTag) ?: emptyList()

    /**
     * Sets the active locale (null = follow the system). Instant and offline — the whole bundle is
     * resident, so no refetch. Emits on [changes] when the locale actually changes.
     *
     * @param persist remember the choice across launches (only when `persistLocaleSelection` is on).
     */
    fun setLocale(locale: Locale?, persist: Boolean = false) {
        val changed = locale?.toLanguageTag() != selectedLocaleValue?.toLanguageTag()
        selectedLocaleValue = locale
        if (persist && config?.persistLocaleSelection == true) {
            settings?.writeSelectedLocaleTag(locale?.toLanguageTag())
        }
        if (changed) notifyTranslationsChanged()
    }

    /** [setLocale] by language tag, e.g. `"ar"` or `"en-US"` (null = follow the system). */
    fun setLocale(languageTag: String?, persist: Boolean = false) =
        setLocale(languageTag?.let(Locale::forLanguageTag), persist)

    // --- reactivity ---

    /** Emits when the active translations change (OTA install or locale switch). Coalesced. */
    val changes: Flow<Unit> get() = changesFlow.asSharedFlow()

    /** Java-friendly equivalent of [changes]. */
    fun addOnChangeListener(listener: OnChangeListener) { changeListeners.addIfAbsent(listener) }
    fun removeOnChangeListener(listener: OnChangeListener) { changeListeners.remove(listener) }

    private fun notifyTranslationsChanged() {
        changesFlow.tryEmit(Unit)
        changeListeners.forEach { it.onTranslationsChanged() }
    }

    // --- adapter bridge (for :wordiy-views / :wordiy-compose; not for app use) ---

    /** Bundle-only lookup (no resource fallback). Returns null if absent in the OTA bundle. */
    @RestrictTo(RestrictTo.Scope.LIBRARY_GROUP)
    fun bundleString(key: String): String? =
        repository?.bundleLookup(key, currentLocaleTag(), Args.None)

    /** Bundle-only lookup with positional (`{0}`,`{1}`) arguments. */
    @RestrictTo(RestrictTo.Scope.LIBRARY_GROUP)
    fun bundleString(key: String, formatArgs: Array<out Any?>): String? =
        repository?.bundleLookup(key, currentLocaleTag(), Args.Indexed(formatArgs.asList()))

    /** Bundle-only plural lookup; binds the named `count` plus positional extras. */
    @RestrictTo(RestrictTo.Scope.LIBRARY_GROUP)
    fun bundlePlural(key: String, quantity: Int, formatArgs: Array<out Any?>): String? =
        repository?.bundleLookup(key, currentLocaleTag(), Args.Plural(quantity, formatArgs.asList()))

    // --- internal ---

    /** The locale used by argument-less [t] calls: the selected locale, else the system default. */
    private fun currentLocaleTag(): String = currentLocale.toLanguageTag()

    /** OTA bundle first, then the app's strings.xml; null if absent in both. Never throws. */
    private fun lookup(key: String, localeTag: String, args: Args): String? {
        val repo = repository ?: return null
        return repo.bundleLookup(key, localeTag, args) ?: resourceFallback?.resolve(key, localeTag, args)
    }

    internal fun requireConfig(): WordiyConfig = config ?: throw WordiyException.NotConfigured

    /** Wiring seam shared by [configure] and tests (which inject collaborators directly). */
    internal fun configureInternal(
        context: Context,
        config: WordiyConfig,
        store: BundleStore,
        repository: TranslationRepository,
        resourceFallback: ResourceFallback,
        settings: Settings,
        coordinator: UpdateCoordinator,
    ) {
        this.appContext = context
        this.config = config
        this.store = store
        this.repository = repository
        this.resourceFallback = resourceFallback
        this.settings = settings
        this.coordinator = coordinator
    }

    /** Resets singleton state. Test-only (the object persists across tests). */
    @RestrictTo(RestrictTo.Scope.TESTS)
    fun resetForTesting() {
        appContext = null
        config = null
        store = null
        coordinator = null
        repository = null
        resourceFallback = null
        settings = null
        selectedLocaleValue = null
        changeListeners.clear()
    }

    private const val BUNDLE_DIR = "wordiy"
    private const val SETTINGS_FILE = "settings.json"
}
