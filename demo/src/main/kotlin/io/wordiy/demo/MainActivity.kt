package io.wordiy.demo

import android.os.Bundle
import androidx.appcompat.app.AppCompatActivity

/**
 * Placeholder demo Activity (Phase 0 scaffold).
 *
 * Real integration arrives in Phase 10: `attachBaseContext(Wordiy.wrap(base))`, a
 * `changes` → `retranslate` collector, OTA strings, and a language switcher.
 */
class MainActivity : AppCompatActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)
    }
}
