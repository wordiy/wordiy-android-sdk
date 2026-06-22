package io.wordiy.sdk.internal.ota

import io.wordiy.sdk.WordiyException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONException
import org.json.JSONObject
import java.io.IOException
import java.io.InputStream
import kotlin.coroutines.CoroutineContext

/** The `bundle` object from a check response. `checksum`/`metadata` are intentionally ignored. */
internal data class BundleInfo(
    val version: String?,
    val downloadUrl: String?,
    val sizeBytes: Long?,
)

/** Parsed `/bundles/check` response. */
internal data class CheckResponse(
    val updateAvailable: Boolean,
    val bundle: BundleInfo?,
)

/** The two OTA HTTP calls. */
internal interface OtaClient {
    /** GET `/bundles/check`. Throws [WordiyException.Network]/[WordiyException.Server]/[WordiyException.InvalidResponse]. */
    suspend fun check(reportedVersion: String): CheckResponse

    /** GET the signed bundle URL, returning the body stream. Throws [WordiyException.Network]/[WordiyException.DownloadFailed]/[WordiyException.EmptyDownload]. */
    suspend fun download(url: String): InputStream
}

/** [OtaClient] backed by OkHttp + org.json. */
internal class OkHttpOtaClient(
    private val client: OkHttpClient,
    private val apiKey: String,
    private val environment: String,
    private val baseUrl: String = Endpoints.BASE_URL,
    private val ioContext: CoroutineContext = Dispatchers.IO,
) : OtaClient {

    override suspend fun check(reportedVersion: String): CheckResponse = withContext(ioContext) {
        val url = (baseUrl.trimEnd('/') + Endpoints.CHECK_PATH).toHttpUrl().newBuilder()
            .addQueryParameter("platform", Endpoints.PLATFORM)
            .addQueryParameter("environment", environment)
            .addQueryParameter("current_version", reportedVersion)
            .build()
        val request = Request.Builder()
            .url(url)
            .header("Api-Key", apiKey)
            .header("Accept", "application/json")
            .get()
            .build()

        val response = try {
            client.newCall(request).execute()
        } catch (e: IOException) {
            throw WordiyException.Network(e)
        }
        response.use { resp ->
            val body = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) {
                throw WordiyException.Server(resp.code, body.ifBlank { resp.message }.take(MAX_ERR))
            }
            parseCheck(body)
        }
    }

    override suspend fun download(url: String): InputStream = withContext(ioContext) {
        val request = Request.Builder().url(url).get().build()
        val response = try {
            client.newCall(request).execute()
        } catch (e: IOException) {
            throw WordiyException.Network(e)
        }
        if (!response.isSuccessful) {
            val code = response.code
            response.close()
            throw WordiyException.DownloadFailed(code)
        }
        // The caller (extractor) reads and closes this stream, releasing the connection.
        response.body?.byteStream() ?: run {
            response.close()
            throw WordiyException.EmptyDownload
        }
    }

    private fun parseCheck(body: String): CheckResponse = try {
        val json = JSONObject(body)
        val bundle = json.optJSONObject("bundle")?.let {
            BundleInfo(
                version = it.optStringOrNull("version"),
                downloadUrl = it.optStringOrNull("download_url"),
                sizeBytes = if (it.has("size_bytes") && !it.isNull("size_bytes")) it.optLong("size_bytes") else null,
            )
        }
        CheckResponse(updateAvailable = json.optBoolean("update_available", false), bundle = bundle)
    } catch (e: JSONException) {
        throw WordiyException.InvalidResponse
    }

    private fun JSONObject.optStringOrNull(key: String): String? =
        if (has(key) && !isNull(key)) optString(key) else null

    private companion object {
        const val MAX_ERR = 200
    }
}
