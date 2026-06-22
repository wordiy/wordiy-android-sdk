package io.wordiy.sdk

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WordiyConfigTest {

    @Test
    fun builder_setsAllFields() {
        val config = WordiyConfig.Builder("api-key", "1.0.0")
            .environment(Environment.STAGING)
            .projectId("proj-123")
            .persistLocaleSelection(false)
            .build()

        assertEquals("api-key", config.apiKey)
        assertEquals("1.0.0", config.currentVersion)
        assertEquals(Environment.STAGING, config.environment)
        assertEquals("proj-123", config.projectId)
        assertFalse(config.persistLocaleSelection)
    }

    @Test
    fun defaults_areProductionNoProjectPersistTrue() {
        val config = WordiyConfig("api-key", "1.0.0")

        assertEquals(Environment.PRODUCTION, config.environment)
        assertNull(config.projectId)
        assertTrue(config.persistLocaleSelection)
    }

    @Test
    fun dsl_appliesBlock() {
        val config = WordiyConfig("api-key", "2.3.4") {
            environment(Environment.DEVELOPMENT)
        }

        assertEquals(Environment.DEVELOPMENT, config.environment)
        assertEquals("2.3.4", config.currentVersion)
    }

    @Test(expected = IllegalArgumentException::class)
    fun blankCurrentVersion_throws() {
        WordiyConfig("api-key", "   ")
    }

    @Test(expected = IllegalArgumentException::class)
    fun blankApiKey_throws() {
        WordiyConfig("", "1.0.0")
    }

    @Test
    fun environment_wireValue_isLowercaseName() {
        assertEquals("production", Environment.PRODUCTION.wireValue)
        assertEquals("staging", Environment.STAGING.wireValue)
        assertEquals("development", Environment.DEVELOPMENT.wireValue)
    }
}
