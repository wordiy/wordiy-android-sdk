package io.wordiy.sdk

/**
 * The content channel the SDK fetches OTA translations from.
 *
 * Sent to the backend as the `environment` query parameter (its lowercase [wireValue]).
 * Independent of the API host, which is an internal SDK constant.
 */
enum class Environment {
    PRODUCTION,
    STAGING,
    DEVELOPMENT;

    /** The value sent on the wire, e.g. `PRODUCTION` -> `"production"`. */
    val wireValue: String get() = name.lowercase()
}
