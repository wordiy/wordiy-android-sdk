package io.wordiy.sdk

/** Reactive progress/result of an OTA update (observed via `Wordiy.updateStatus`). */
sealed interface UpdateStatus {
    /** Contacting the check endpoint. */
    data object Checking : UpdateStatus

    /** A newer bundle is available and downloading. */
    data object Downloading : UpdateStatus

    /** A new bundle was installed and is now active. */
    data class Installed(val version: String) : UpdateStatus

    /** Already on the latest bundle; nothing downloaded. */
    data object UpToDate : UpdateStatus

    /** The update failed; the previously installed bundle is left intact. */
    data class Failed(val error: WordiyException) : UpdateStatus
}
