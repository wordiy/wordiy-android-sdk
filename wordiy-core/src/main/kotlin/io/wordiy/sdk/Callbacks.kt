package io.wordiy.sdk

/** Java-friendly callback for the non-coroutine `checkForUpdates` overload. Invoked on the main thread. */
fun interface ResultCallback<T> {
    fun onResult(result: Result<T>)
}

/** Java-friendly listener for translation changes (install or locale switch). The Kotlin-idiomatic
 *  form is the `Wordiy.changes` flow. */
fun interface OnChangeListener {
    fun onTranslationsChanged()
}
