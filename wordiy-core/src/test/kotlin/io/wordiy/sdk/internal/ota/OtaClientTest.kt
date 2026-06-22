package io.wordiy.sdk.internal.ota

import io.wordiy.sdk.WordiyException
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class OtaClientTest {

    private lateinit var server: MockWebServer

    @Before
    fun setUp() {
        server = MockWebServer()
        server.start()
    }

    @After
    fun tearDown() {
        runCatching { server.shutdown() }
    }

    private fun client(baseUrl: String = server.url("/api/v1").toString()) = OkHttpOtaClient(
        client = OkHttpClient(),
        apiKey = "test-key",
        environment = "production",
        baseUrl = baseUrl,
    )

    @Test
    fun check_parsesUpdateAvailableBundle() = runBlocking {
        server.enqueue(
            MockResponse().setBody(
                """{"update_available":true,"bundle":{"version":"1.3.6","download_url":"https://cdn/x.zip","checksum":"abc==","size_bytes":623,"metadata":{}}}""",
            ),
        )

        val result = client().check("1.0.0")

        assertTrue(result.updateAvailable)
        assertEquals("1.3.6", result.bundle?.version)
        assertEquals("https://cdn/x.zip", result.bundle?.downloadUrl)
        assertEquals(623L, result.bundle?.sizeBytes)
    }

    @Test
    fun check_sendsExpectedRequest() = runBlocking {
        server.enqueue(MockResponse().setBody("""{"update_available":false}"""))

        client().check("1.2.3")

        val recorded = server.takeRequest()
        assertEquals("GET", recorded.method)
        assertEquals("test-key", recorded.getHeader("Api-Key"))
        val url = recorded.requestUrl!!
        assertTrue(url.encodedPath.endsWith("/bundles/check"))
        assertEquals("android", url.queryParameter("platform"))
        assertEquals("production", url.queryParameter("environment"))
        assertEquals("1.2.3", url.queryParameter("current_version"))
    }

    @Test
    fun check_updateNotAvailable_hasNoBundle() = runBlocking {
        server.enqueue(MockResponse().setBody("""{"update_available":false}"""))

        val result = client().check("1.0.0")

        assertFalse(result.updateAvailable)
        assertNull(result.bundle)
    }

    @Test
    fun check_serverError_throwsServerWithCode() {
        server.enqueue(MockResponse().setResponseCode(503).setBody("maintenance"))

        val ex = assertThrows(WordiyException.Server::class.java) {
            runBlocking { client().check("1.0.0") }
        }
        assertEquals(503, ex.statusCode)
    }

    @Test
    fun check_malformedJson_throwsInvalidResponse() {
        server.enqueue(MockResponse().setBody("this is not json"))

        assertThrows(WordiyException.InvalidResponse::class.java) {
            runBlocking { client().check("1.0.0") }
        }
    }

    @Test
    fun check_connectionFailure_throwsNetwork() {
        server.shutdown() // nothing listening
        assertThrows(WordiyException.Network::class.java) {
            runBlocking { client().check("1.0.0") }
        }
    }

    @Test
    fun download_streamsBody() = runBlocking {
        server.enqueue(MockResponse().setBody("zip-bytes-here"))

        val stream = client().download(server.url("/file.zip").toString())

        assertEquals("zip-bytes-here", stream.readBytes().decodeToString())
    }

    @Test
    fun download_httpError_throwsDownloadFailedWithCode() {
        server.enqueue(MockResponse().setResponseCode(404))

        val ex = assertThrows(WordiyException.DownloadFailed::class.java) {
            runBlocking { client().download(server.url("/missing.zip").toString()) }
        }
        assertEquals(404, ex.statusCode)
    }
}
