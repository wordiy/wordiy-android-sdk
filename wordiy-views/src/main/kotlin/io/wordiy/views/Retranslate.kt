package io.wordiy.views

import android.app.Activity
import android.view.View
import io.wordiy.sdk.Wordiy

/**
 * Re-applies translations in place to an already-inflated view tree (after a locale switch or OTA
 * install) using the resIds tagged at inflation time. Call from a `Wordiy.changes` collector — or
 * use `Activity.recreate()` for a full re-inflate. Main thread only.
 */
fun Wordiy.retranslate(root: View) = WordiyInflaterFactory.retranslate(root)

fun Wordiy.retranslate(activity: Activity) {
    activity.window?.decorView?.let { WordiyInflaterFactory.retranslate(it) }
}
