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
 * Tier 1 demo: zero-touch integration. The only SDK-specific line here is [attachBaseContext];
 * everything else uses ordinary Android APIs (`@string/...` in XML, `getString(...)` in code).
 */
class MainActivity : AppCompatActivity() {

    // The one line that makes getString / XML resolve OTA translations.
    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(Wordiy.wrap(newBase))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        val subtitle = findViewById<TextView>(R.id.subtitle)
        val status = findViewById<TextView>(R.id.status)
        subtitle.text = getString(R.string.home_subtitle) // zero-touch: ordinary getString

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

        // Refresh visible strings after an OTA install (programmatic ones are re-set manually).
        lifecycleScope.launch {
            Wordiy.changes.collect {
                Wordiy.retranslate(this@MainActivity)
                subtitle.text = getString(R.string.home_subtitle)
            }
        }

        // Auto-check once on launch (fire-and-forget; never crashes).
        lifecycleScope.launch { runCatching { Wordiy.checkForUpdates() } }
    }

    private fun switchTo(tag: String) {
        Wordiy.setLocale(tag, persist = true)
        recreate()
    }
}
