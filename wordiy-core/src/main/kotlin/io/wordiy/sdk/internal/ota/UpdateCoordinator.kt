package io.wordiy.sdk.internal.ota

import io.wordiy.sdk.UpdateStatus
import io.wordiy.sdk.WordiyException
import io.wordiy.sdk.internal.bundle.BundleExtractor
import io.wordiy.sdk.internal.bundle.BundleStore
import io.wordiy.sdk.internal.bundle.InstalledBundle
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.concurrent.atomic.AtomicBoolean

/**
 * The OTA state machine: check -> (download -> extract -> atomic install) -> reload.
 *
 * Single-flight (a concurrent call throws [WordiyException.AlreadyUpdating]); emits [UpdateStatus]
 * at each transition; the active bundle is only ever replaced at [BundleStore.install], so any
 * failure leaves the previous bundle intact.
 */
internal class UpdateCoordinator(
    private val client: OtaClient,
    private val extractor: BundleExtractor,
    private val store: BundleStore,
    private val reportedVersion: () -> String,
    private val onStatus: (UpdateStatus) -> Unit = {},
    private val onInstalled: (InstalledBundle) -> Unit = {},
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) {
    private val updating = AtomicBoolean(false)

    /** Returns true if a new bundle was installed, false if already up to date. Throws [WordiyException]. */
    suspend fun checkForUpdates(): Boolean {
        if (!updating.compareAndSet(false, true)) throw WordiyException.AlreadyUpdating
        try {
            onStatus(UpdateStatus.Checking)
            val response = client.check(reportedVersion())
            if (!response.updateAvailable) {
                onStatus(UpdateStatus.UpToDate)
                return false
            }

            val version = response.bundle?.version
            val url = response.bundle?.downloadUrl
            if (version.isNullOrBlank() || url.isNullOrBlank()) {
                throw WordiyException.InvalidResponse
            }

            onStatus(UpdateStatus.Downloading)
            val installed = withContext(ioDispatcher) {
                val localeFiles = extractor.extract(client.download(url))
                store.install(localeFiles, version)
            }

            onInstalled(installed)
            onStatus(UpdateStatus.Installed(version))
            return true
        } catch (e: CancellationException) {
            throw e // never swallow coroutine cancellation
        } catch (e: WordiyException) {
            onStatus(UpdateStatus.Failed(e))
            throw e
        } catch (e: Throwable) {
            val wrapped = WordiyException.Io(e)
            onStatus(UpdateStatus.Failed(wrapped))
            throw wrapped
        } finally {
            updating.set(false)
        }
    }
}
