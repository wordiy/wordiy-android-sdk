package io.wordiy.views

import android.content.Context
import io.wordiy.sdk.Wordiy

/**
 * Wraps an Activity's base context so `getString`/XML resolve OTA translations (falling back to the
 * app's bundled resources). Use in `Activity.attachBaseContext`:
 *
 * ```
 * override fun attachBaseContext(base: Context) = super.attachBaseContext(Wordiy.wrap(base))
 * ```
 *
 * Lenient (returns [base] unchanged before `Wordiy.configure(...)`) and idempotent.
 */
fun Wordiy.wrap(base: Context): Context = WordiyContextWrapper.wrap(base)
