package io.wordiy.demo

import android.app.Application
import io.wordiy.sdk.Environment
import io.wordiy.sdk.Wordiy
import io.wordiy.sdk.WordiyConfig

class DemoApp : Application() {
    override fun onCreate() {
        super.onCreate()
        // The whole SDK setup: one call, no network. currentVersion is intentionally low so the
        // staging backend reports an update on the first check.
        Wordiy.configure(
            this,
            WordiyConfig(apiKey = BuildConfig.WORDIY_KEY, currentVersion = "1.0.0") {
                environment(Environment.PRODUCTION)
            },
        )
    }
}
