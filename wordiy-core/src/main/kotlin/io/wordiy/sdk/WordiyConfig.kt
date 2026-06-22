package io.wordiy.sdk

/**
 * Immutable configuration for the Wordiy SDK. Build with the [Builder] (Java-friendly) or the
 * Kotlin DSL: `WordiyConfig(apiKey, currentVersion) { environment(...) }`.
 *
 * @property apiKey the project-scoped Content Delivery key, sent as the `Api-Key` header.
 * @property currentVersion the localization version your app ships with (its baseline), e.g. "1.0.0".
 * @property environment the content channel to fetch from. Defaults to [Environment.PRODUCTION].
 * @property projectId optional, reserved for future use; not sent in the bundle-check request.
 * @property persistLocaleSelection whether a user-selected locale is remembered across launches.
 */
class WordiyConfig private constructor(
    val apiKey: String,
    val currentVersion: String,
    val environment: Environment,
    val projectId: String?,
    val persistLocaleSelection: Boolean,
) {
    /** Java-friendly builder. */
    class Builder(
        private val apiKey: String,
        private val currentVersion: String,
    ) {
        private var environment: Environment = Environment.PRODUCTION
        private var projectId: String? = null
        private var persistLocaleSelection: Boolean = true

        fun environment(environment: Environment) = apply { this.environment = environment }
        fun projectId(projectId: String) = apply { this.projectId = projectId }
        fun persistLocaleSelection(enabled: Boolean) = apply { this.persistLocaleSelection = enabled }

        fun build(): WordiyConfig {
            require(apiKey.isNotBlank()) { "WordiyConfig.apiKey must not be blank" }
            require(currentVersion.isNotBlank()) { "WordiyConfig.currentVersion must not be blank" }
            return WordiyConfig(apiKey, currentVersion, environment, projectId, persistLocaleSelection)
        }
    }

    companion object {
        /** Kotlin DSL: `WordiyConfig("key", "1.0.0") { environment(Environment.STAGING) }`. */
        operator fun invoke(
            apiKey: String,
            currentVersion: String,
            block: Builder.() -> Unit = {},
        ): WordiyConfig = Builder(apiKey, currentVersion).apply(block).build()
    }
}
