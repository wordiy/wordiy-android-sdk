package io.wordiy.sdk.internal.translations

/**
 * BCP-47 progressive fallback for locale tags, e.g.
 * `zh-Hans-CN` -> `[zh-Hans-CN, zh-Hans, zh]`, `ar-EG` -> `[ar-EG, ar]`, `en` -> `[en]`.
 * Tags are normalized to use `-` separators.
 */
internal object LocaleResolver {

    fun candidates(localeTag: String): List<String> {
        val normalized = localeTag.trim().replace('_', '-').trim('-')
        if (normalized.isEmpty()) return emptyList()
        val parts = normalized.split('-')
        return (parts.size downTo 1).map { parts.take(it).joinToString("-") }
    }

    /** Candidates restricted to (and ordered by) what the bundle actually provides. */
    fun resolve(localeTag: String, available: Set<String>): List<String> =
        candidates(localeTag).filter { it in available }
}
