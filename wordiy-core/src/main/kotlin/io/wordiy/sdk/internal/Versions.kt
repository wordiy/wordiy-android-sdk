package io.wordiy.sdk.internal

/** Returns the higher of two dot-separated versions, e.g. maxVersion("1.2.0", "1.10.0") == "1.10.0". */
internal fun maxVersion(a: String, b: String): String =
    if (compareVersions(a, b) >= 0) a else b

/**
 * Compares two dot-separated versions numerically. Tolerant: an optional leading `v`/`V` and any
 * pre-release/build suffix (after `-` or `+`) are ignored; missing components are treated as 0.
 * Returns <0, 0, or >0.
 */
internal fun compareVersions(a: String, b: String): Int {
    val pa = parseVersion(a)
    val pb = parseVersion(b)
    for (i in 0 until maxOf(pa.size, pb.size)) {
        val x = pa.getOrElse(i) { 0 }
        val y = pb.getOrElse(i) { 0 }
        if (x != y) return x.compareTo(y)
    }
    return 0
}

private fun parseVersion(v: String): List<Int> {
    val trimmed = v.trim().removePrefix("v").removePrefix("V")
    val core = trimmed.split('-', '+').firstOrNull() ?: trimmed
    return core.split('.').map { it.toIntOrNull() ?: 0 }
}
