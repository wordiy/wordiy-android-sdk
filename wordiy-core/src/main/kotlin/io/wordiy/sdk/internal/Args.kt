package io.wordiy.sdk.internal

/**
 * Translation arguments by kind, mirroring the native Android call sites:
 * - [None]    -> no substitution (plain `getString(id)` / `t(key)`)
 * - [Indexed] -> positional printf args (`getString(id, a, b)` / `t(key, a, b)`)
 * - [Plural]  -> a CLDR count for category selection plus positional printf args
 *               (`getQuantityString(id, n, args)` / `tPlural(key, n, args)`)
 *
 * Values are printf-style (`%s`, `%1$s`, `%d`), formatted with `String.format`. There are no named
 * placeholders — native `getString`/`getQuantityString` pass arguments positionally, so the OTA
 * format is positional too (see the Android export decision).
 */
internal sealed interface Args {
    data object None : Args
    data class Indexed(val list: List<Any?>) : Args
    data class Plural(val count: Int, val extra: List<Any?> = emptyList()) : Args

    /**
     * The positional arguments passed to `String.format`. For [Plural] this is [Plural.extra] only —
     * the count is used for category selection, not auto-injected, exactly as Android requires the
     * caller to pass it explicitly (`getQuantityString(id, n, n)`).
     */
    fun formatArgs(): List<Any?> = when (this) {
        None -> emptyList()
        is Indexed -> list
        is Plural -> extra
    }

    /** The plural count for CLDR category selection, or null when this is not a plural lookup. */
    fun pluralCount(): Int? = (this as? Plural)?.count
}
