package io.wordiy.sdk.internal.settings

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class SettingsTest {

    @get:Rule
    val tmp = TemporaryFolder()

    private fun settingsFile() = File(tmp.newFolder(), "settings.json")

    @Test
    fun absentFile_readsNull() {
        assertNull(Settings(settingsFile()).readSelectedLocaleTag())
    }

    @Test
    fun write_then_read_roundTrips_acrossInstances() {
        val file = settingsFile()
        Settings(file).writeSelectedLocaleTag("ar")
        assertEquals("ar", Settings(file).readSelectedLocaleTag()) // fresh instance = simulated relaunch
    }

    @Test
    fun writeNull_clearsSelection() {
        val file = settingsFile()
        val settings = Settings(file)
        settings.writeSelectedLocaleTag("ar")
        settings.writeSelectedLocaleTag(null)
        assertNull(settings.readSelectedLocaleTag())
    }
}
