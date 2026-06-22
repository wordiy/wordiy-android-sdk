package io.wordiy.sdk.internal.ota

/**
 * API host + paths. **Internal — never user-configurable.** SDK users only choose the *content
 * channel* via `Environment` (the `environment` query param), which is independent of the host.
 */
internal object Endpoints {
    /**
     * Pre-GA: staging host (not all APIs are in prod yet).
     * GA checklist: flip to `https://www.wordiy.dev/api/v1` for the published SDK
     * (ideally wired to a build flag so debug builds can still point at staging).
     */
    const val BASE_URL = "https://stg.wordiy.dev/api/v1"
    const val CHECK_PATH = "/bundles/check"
    const val PLATFORM = "android"
}
