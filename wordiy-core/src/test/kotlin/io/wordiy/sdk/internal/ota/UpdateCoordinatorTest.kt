package io.wordiy.sdk.internal.ota

import io.wordiy.sdk.UpdateStatus
import io.wordiy.sdk.WordiyException
import io.wordiy.sdk.internal.bundle.BundleStore
import io.wordiy.sdk.internal.bundle.ZipBundleExtractor
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okio.Buffer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class UpdateCoordinatorTest {

    @get:Rule
    val tmp = TemporaryFolder()

    private lateinit var server: MockWebServer

    @Before
    fun setUp() {
        server = MockWebServer().also { it.start() }
    }

    @After
    fun tearDown() {
        runCatching { server.shutdown() }
    }

    private fun zipBytes(vararg entries: Pair<String, String>): ByteArray {
        val baos = ByteArrayOutputStream()
        ZipOutputStream(baos).use { zos ->
            entries.forEach { (name, content) ->
                zos.putNextEntry(ZipEntry(name))
                zos.write(content.toByteArray())
                zos.closeEntry()
            }
        }
        return baos.toByteArray()
    }

    private fun realClient() = OkHttpOtaClient(
        client = OkHttpClient(),
        apiKey = "k",
        environment = "production",
        baseUrl = server.url("/api/v1").toString(),
    )

    @Test
    fun checkForUpdates_downloadsExtractsAndInstalls() = runBlocking {
        val store = BundleStore(tmp.newFolder())
        val statuses = mutableListOf<UpdateStatus>()
        val downloadUrl = server.url("/bundle.zip").toString()
        server.enqueue(
            MockResponse().setBody(
                """{"update_available":true,"bundle":{"version":"1.3.6","download_url":"$downloadUrl","size_bytes":1}}""",
            ),
        )
        server.enqueue(MockResponse().setBody(Buffer().write(zipBytes("en.json" to """{"k":"hi"}""", "ar.json" to "{}"))))

        val coordinator = UpdateCoordinator(realClient(), ZipBundleExtractor(), store, { "1.0.0" }, onStatus = statuses::add)
        val updated = coordinator.checkForUpdates()

        assertTrue(updated)
        assertEquals("1.3.6", store.installedVersion())
        assertEquals(listOf("ar", "en"), store.loadActive()!!.localeTags)
        assertEquals(
            listOf(UpdateStatus.Checking, UpdateStatus.Downloading, UpdateStatus.Installed("1.3.6")),
            statuses,
        )
    }

    @Test
    fun checkForUpdates_upToDate_doesNothing() = runBlocking {
        val store = BundleStore(tmp.newFolder())
        val statuses = mutableListOf<UpdateStatus>()
        server.enqueue(MockResponse().setBody("""{"update_available":false}"""))

        val coordinator = UpdateCoordinator(realClient(), ZipBundleExtractor(), store, { "1.0.0" }, onStatus = statuses::add)
        val updated = coordinator.checkForUpdates()

        assertFalse(updated)
        assertNull(store.installedVersion())
        assertEquals(listOf(UpdateStatus.Checking, UpdateStatus.UpToDate), statuses)
    }

    @Test
    fun concurrentCheck_throwsAlreadyUpdating() = runBlocking {
        val gate = CompletableDeferred<Unit>()
        val gated = GatedOtaClient(gate)
        val coordinator = UpdateCoordinator(gated, ZipBundleExtractor(), BundleStore(tmp.newFolder()), { "1.0.0" })

        val first = async { coordinator.checkForUpdates() }
        gated.checkStarted.await() // first call is now inside check()

        val secondError = runCatching { coordinator.checkForUpdates() }.exceptionOrNull()
        assertTrue(secondError is WordiyException.AlreadyUpdating)

        gate.complete(Unit)
        assertFalse(first.await()) // first completes normally (update_available=false)
    }

    @Test
    fun failedExtraction_leavesPreviousBundleIntact_andEmitsFailed() {
        val store = BundleStore(tmp.newFolder())
        store.install(mapOf("en" to "{}".toByteArray()), "1.0.0") // pre-existing good bundle
        val statuses = mutableListOf<UpdateStatus>()
        val client = FakeOtaClient(
            response = CheckResponse(true, BundleInfo("2.0.0", "https://cdn/x.zip", null)),
            downloadBytes = "definitely not a zip".toByteArray(),
        )
        val coordinator = UpdateCoordinator(client, ZipBundleExtractor(), store, { "1.0.0" }, onStatus = statuses::add)

        val error = runCatching { runBlocking { coordinator.checkForUpdates() } }.exceptionOrNull()

        assertTrue(error is WordiyException)
        assertEquals("1.0.0", store.installedVersion()) // previous bundle intact
        assertTrue(statuses.last() is UpdateStatus.Failed)
    }

    @Test
    fun updateAvailableButNoDownloadUrl_throwsInvalidResponse() {
        val client = FakeOtaClient(response = CheckResponse(true, BundleInfo("2.0.0", downloadUrl = null, sizeBytes = null)))
        val coordinator = UpdateCoordinator(client, ZipBundleExtractor(), BundleStore(tmp.newFolder()), { "1.0.0" })

        val error = runCatching { runBlocking { coordinator.checkForUpdates() } }.exceptionOrNull()

        assertTrue(error is WordiyException.InvalidResponse)
    }

    // --- fakes ---

    private class FakeOtaClient(
        private val response: CheckResponse,
        private val downloadBytes: ByteArray = ByteArray(0),
    ) : OtaClient {
        override suspend fun check(reportedVersion: String) = response
        override suspend fun download(url: String): InputStream = ByteArrayInputStream(downloadBytes)
    }

    private class GatedOtaClient(private val gate: CompletableDeferred<Unit>) : OtaClient {
        val checkStarted = CompletableDeferred<Unit>()
        override suspend fun check(reportedVersion: String): CheckResponse {
            checkStarted.complete(Unit)
            gate.await()
            return CheckResponse(updateAvailable = false, bundle = null)
        }
        override suspend fun download(url: String): InputStream = ByteArrayInputStream(ByteArray(0))
    }
}
