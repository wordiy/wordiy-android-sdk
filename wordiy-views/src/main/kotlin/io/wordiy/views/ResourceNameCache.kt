package io.wordiy.views

import android.content.res.Resources
import java.util.concurrent.ConcurrentHashMap

/** Caches `resId -> resource entry name` (the value passed to `getResourceEntryName`). */
internal object ResourceNameCache {
    private val cache = ConcurrentHashMap<Int, String>()

    fun entryName(resources: Resources, resId: Int): String? {
        cache[resId]?.let { return it }
        return runCatching { resources.getResourceEntryName(resId) }
            .getOrNull()
            ?.also { cache[resId] = it }
    }
}
