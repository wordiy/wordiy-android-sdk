package io.wordiy.sdk

import android.content.Context
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import org.mockito.Mockito

class WordiyTest {

    private fun mockContext(): Context {
        val ctx = Mockito.mock(Context::class.java)
        Mockito.`when`(ctx.applicationContext).thenReturn(ctx)
        return ctx
    }

    @After
    fun tearDown() = Wordiy.resetForTesting()

    @Test
    fun configure_flipsIsConfigured() {
        assertFalse(Wordiy.isConfigured)
        Wordiy.configure(mockContext(), WordiyConfig("api-key", "1.0.0"))
        assertTrue(Wordiy.isConfigured)
    }

    @Test
    fun reportedVersion_equalsCurrentVersion_whenNothingInstalled() {
        Wordiy.configure(mockContext(), WordiyConfig("api-key", "1.2.3"))
        assertEquals("1.2.3", Wordiy.reportedVersion)
    }

    @Test
    fun reportedVersion_throwsNotConfigured_beforeConfigure() {
        assertThrows(WordiyException.NotConfigured::class.java) { Wordiy.reportedVersion }
    }
}
