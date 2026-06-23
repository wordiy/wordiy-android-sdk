package io.wordiy.sdk.internal

/**
 * Translation arguments by kind. Bridges the call site's argument shape to ICU placeholders:
 * - [Named] -> `{name}` (the explicit `t(key, "name" to v)` API)
 * - [Indexed] -> `{0}`, `{1}` (the Views `getString(id, args)` path)
 * - [Plural] -> `{count, plural, ...}` (count bound by name; extras numbered)
 */
internal sealed interface Args {
    data object None : Args
    data class Named(val map: Map<String, Any?>) : Args
    data class Indexed(val list: List<Any?>) : Args
    data class Plural(val count: Int, val extra: List<Any?> = emptyList()) : Args

    /** Flattens to a `name -> value` map usable by i18n4k's MessageParametersMap (nulls dropped). */
    fun toParameterMap(): Map<String, Any> = when (this) {
        is None -> emptyMap()
        is Named -> map.filterValuesNotNull()
        is Indexed -> list.toIndexedMap()
        is Plural -> (mapOf<String, Any?>("count" to count) + extra.toIndexedNamedPairs()).filterValuesNotNull()
    }
}

private fun Map<String, Any?>.filterValuesNotNull(): Map<String, Any> =
    buildMap { this@filterValuesNotNull.forEach { (k, v) -> if (v != null) put(k, v) } }

private fun List<Any?>.toIndexedMap(): Map<String, Any> =
    buildMap { this@toIndexedMap.forEachIndexed { i, v -> if (v != null) put(i.toString(), v) } }

private fun List<Any?>.toIndexedNamedPairs(): List<Pair<String, Any?>> =
    mapIndexed { i, v -> i.toString() to v }
