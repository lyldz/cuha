package com.lyldz.cuha

import com.lyldz.cuha.core.Version
import com.lyldz.cuha.data.CuhaSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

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
}
