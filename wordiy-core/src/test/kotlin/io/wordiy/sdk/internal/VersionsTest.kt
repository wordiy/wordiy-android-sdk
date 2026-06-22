package io.wordiy.sdk.internal

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class VersionsTest {

    @Test
    fun maxVersion_picksNumericallyHigher() {
        assertEquals("1.10.0", maxVersion("1.2.0", "1.10.0")) // not lexicographic
        assertEquals("2.0.0", maxVersion("2.0.0", "1.9.9"))
        assertEquals("1.0.0", maxVersion("1.0.0", "1.0.0"))
    }

    @Test
    fun compareVersions_ignoresPrefixAndSuffix() {
        assertEquals(0, compareVersions("v1.0.0", "1.0.0"))
        assertEquals(0, compareVersions("1.0.0", "1.0.0-beta.1")) // pre-release stripped
        assertEquals(0, compareVersions("1.0.0+build7", "1.0.0"))
    }

    @Test
    fun compareVersions_handlesDifferingLengths() {
        assertEquals(0, compareVersions("1.0", "1.0.0"))
        assertTrue(compareVersions("1.0.1", "1.0") > 0)
        assertTrue(compareVersions("1.0", "1.0.1") < 0)
    }
}
