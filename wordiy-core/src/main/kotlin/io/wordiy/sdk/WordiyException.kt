package io.wordiy.sdk

/**
 * Every failure surfaced by the SDK is one of these. Thrown from [Wordiy.checkForUpdates] and
 * carried by [UpdateStatus.Failed]. Lookups (`t()`) never throw. The SDK never crashes the host app.
 */
sealed class WordiyException(message: String, cause: Throwable? = null) : Exception(message, cause) {

    /** `Wordiy.configure(...)` has not been called. */
    data object NotConfigured : WordiyException("Wordiy.configure(...) has not been called")

    /** A check/update is already in progress. */
    data object AlreadyUpdating : WordiyException("An update is already in progress")

    /** A transport-level failure (no connectivity, timeout, TLS, ...). */
    class Network(cause: Throwable) : WordiyException("Network error", cause)

    /** The check endpoint returned a non-success status. */
    class Server(val statusCode: Int, val serverMessage: String? = null) :
        WordiyException("Server error $statusCode" + (serverMessage?.let { ": $it" } ?: ""))

    /** The check response could not be parsed into the expected shape. */
    data object InvalidResponse : WordiyException("The check response could not be parsed")

    /** Downloading the bundle archive failed at the HTTP level. */
    class DownloadFailed(val statusCode: Int? = null) :
        WordiyException("Bundle download failed" + (statusCode?.let { " (HTTP $it)" } ?: ""))

    /** The downloaded archive was empty. */
    data object EmptyDownload : WordiyException("The downloaded bundle was empty")

    /** The archive could not be unzipped (corrupt, or rejected by a safety guard). */
    class UnzipFailed(reason: String) : WordiyException("Failed to unzip the bundle: $reason")

    /** The archive contained no locale files. */
    data object InvalidBundle : WordiyException("The archive contained no locale files")

    /** A filesystem error occurred while installing the bundle. */
    class Io(cause: Throwable) : WordiyException("Filesystem error", cause)
}
