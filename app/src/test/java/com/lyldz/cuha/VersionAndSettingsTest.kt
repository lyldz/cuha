package com.lyldz.cuha

import com.lyldz.cuha.core.Version
import com.lyldz.cuha.data.CuhaSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.math.BigInteger

class VersionAndSettingsTest {

    @Test
    fun semVerComparisonWorksCorrectly() {
        assertTrue(Version.isNewer("v0.2.0", "0.1.0"))
        assertTrue(Version.isNewer("0.1.1", "0.1.0"))
        assertFalse(Version.isNewer("v0.1.0", "0.1.0"))
        assertFalse(Version.isNewer("0.0.9", "0.1.0"))
    }

    @Test
    fun settingsSanitizedPreservesDefaults() {
        val defaults = CuhaSettings()
        assertEquals(defaults, defaults.sanitized())
    }

    @Test
    fun semVerOverflowSafeNumericComparison() {
        assertFalse(Version.isNewer("v0.0.1", "0.0.2147483648"))
        assertTrue(Version.isNewer("v0.0.2147483648", "0.0.1"))
        assertFalse(Version.isNewer("v0.0.1", "0.0.999999999999"))
        assertTrue(Version.isNewer("v0.0.999999999999", "0.0.1"))
        assertEquals(
            listOf(BigInteger.ZERO, BigInteger.ZERO, BigInteger("2147483648")),
            Version.parseSemVer("v0.0.2147483648")
        )
    }

    @Test
    fun semVerPrereleaseAndBuildMetadataOrdering() {
        assertTrue(Version.isNewer("v0.0.0", "0.0.0-alpha"))
        assertFalse(Version.isNewer("0.0.0-alpha", "v0.0.0"))
        assertFalse(Version.isNewer("0.0.0+build.1", "0.0.0+build.2"))
        assertFalse(Version.isNewer("0.0.0", "0.0.0+build.7"))
        assertTrue(Version.isNewer("0.0.0+build.1", "0.0.0-alpha"))

        val ordered = listOf(
            "1.0.0-alpha",
            "1.0.0-alpha.1",
            "1.0.0-alpha.beta",
            "1.0.0-beta",
            "1.0.0-beta.2",
            "1.0.0-beta.11",
            "1.0.0-rc.1",
            "1.0.0"
        )
        for (i in ordered.indices) {
            for (j in ordered.indices) {
                val expectedNewer = i > j
                assertEquals(
                    "isNewer(${ordered[i]}, ${ordered[j]})",
                    expectedNewer,
                    Version.isNewer(ordered[i], ordered[j])
                )
            }
        }
    }
}
