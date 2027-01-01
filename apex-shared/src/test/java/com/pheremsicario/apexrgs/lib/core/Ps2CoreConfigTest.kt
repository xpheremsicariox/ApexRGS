package com.pheremsicario.apexrgs.lib.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class Ps2CoreConfigTest {
    @Test
    fun emptyConfigGetsSectionAndKey() {
        assertEquals(
            "[EmuCore]\nWarnAboutUnsafeSettings = false\n" +
                "[EmuCore/GS]\nOsdShowMessages = false\n",
            Ps2CoreConfig.merge(""),
        )
    }

    @Test
    fun existingKeysAndSectionsPreserved() {
        val existing =
            "[EmuCore]\nEnableWideScreenPatches = true\n\n[EmuCore/GS]\nOsdShowMessages = true\n"
        val merged = Ps2CoreConfig.merge(existing)
        assertTrue(merged.contains("EnableWideScreenPatches = true"))
        assertTrue(merged.contains("OsdShowMessages = false"))
        assertFalse(merged.contains("OsdShowMessages = true"))
        assertTrue(merged.contains("WarnAboutUnsafeSettings = false"))
        // Key lands inside EmuCore, before the GS section.
        assertTrue(merged.indexOf("WarnAboutUnsafeSettings") < merged.indexOf("[EmuCore/GS]"))
    }

    @Test
    fun trueValueReplacedInPlaceNotDuplicated() {
        val existing = "[EmuCore]\nWarnAboutUnsafeSettings = true\n[Other]\nWarnAboutUnsafeSettings = true\n"
        val merged = Ps2CoreConfig.merge(existing)
        assertEquals(1, merged.split("WarnAboutUnsafeSettings = false").size - 1)
        // Other section's key untouched.
        assertTrue(merged.contains("[Other]\nWarnAboutUnsafeSettings = true"))
    }

    @Test
    fun mergeIsIdempotent() {
        val once = Ps2CoreConfig.merge("[EmuCore]\nFoo = bar\n")
        assertEquals(once, Ps2CoreConfig.merge(once))
    }
}
