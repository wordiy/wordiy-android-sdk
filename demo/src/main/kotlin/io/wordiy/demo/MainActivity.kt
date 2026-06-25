package io.wordiy.demo

import android.content.Context
import android.os.Bundle
import android.widget.Button
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import io.wordiy.sdk.Wordiy
import io.wordiy.views.retranslate
import io.wordiy.views.wrap
import kotlinx.coroutines.launch

/**
 * Demo: zero-touch integration. The only SDK-specific line is [attachBaseContext]; everything else
 * uses ordinary Android APIs that resolve OTA translations transparently:
 *  - plain strings via `@string/...` (XML) and `getString(...)` (code)
 *  - a variable via `getString(R.string.home_greeting, name)` (+ the advanced `Wordiy.t(...)`)
 *  - a plural via `getQuantityString(R.plurals.cart_item_count, n, n)`
 */
class MainActivity : AppCompatActivity() {

    private var cartCount = 1

    // The one line that makes getString / getQuantityString / XML resolve OTA translations.
    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(Wordiy.wrap(newBase))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        val subtitle = findViewById<TextView>(R.id.subtitle)
        val greeting = findViewById<TextView>(R.id.greeting)
        val greetingAdvanced = findViewById<TextView>(R.id.greeting_advanced)
        val cartCountView = findViewById<TextView>(R.id.cart_count)
        val status = findViewById<TextView>(R.id.status)

        // Programmatic strings: re-applied here and again whenever translations change.
        fun render() {
            subtitle.text = getString(R.string.home_subtitle)                  // plain, zero-touch
            greeting.text = getString(R.string.home_greeting, USER_NAME)       // variable, zero-touch
            greetingAdvanced.text =                                            // variable, advanced API
                "via Wordiy.t(): " + Wordiy.t("home_greeting", USER_NAME)
            cartCountView.text =                                               // plural, zero-touch
                resources.getQuantityString(R.plurals.cart_item_count, cartCount, cartCount)
        }
        render()

        findViewById<Button>(R.id.btn_minus).setOnClickListener {
            if (cartCount > 0) cartCount--
            render()
        }
        findViewById<Button>(R.id.btn_plus).setOnClickListener {
            cartCount++
            render()
        }

        findViewById<Button>(R.id.btn_check).setOnClickListener {
            lifecycleScope.launch {
                status.text = runCatching { Wordiy.checkForUpdates() }.fold(
                    onSuccess = { updated ->
                        if (updated) "Updated to v${Wordiy.installedVersion}" else "Already up to date"
                    },
                    onFailure = { "Update failed: ${it.message}" },
                )
            }
        }

        // Live language switch (recreate re-inflates in the new locale, incl. RTL).
        findViewById<Button>(R.id.btn_en).setOnClickListener { switchTo("en") }
        findViewById<Button>(R.id.btn_ar).setOnClickListener { switchTo("ar") }

        // Refresh after an OTA install: XML-bound views via retranslate(); programmatic ones re-set.
        lifecycleScope.launch {
            Wordiy.changes.collect {
                Wordiy.retranslate(this@MainActivity)
                render()
            }
        }

        // Auto-check once on launch (fire-and-forget; never crashes).
        lifecycleScope.launch { runCatching { Wordiy.checkForUpdates() } }
    }

    private fun switchTo(tag: String) {
        Wordiy.setLocale(tag, persist = true)
        recreate()
    }

    private companion object {
        const val USER_NAME = "Sami"
    }
}
