package com.pheremsicario.apexrgs.app.shared.settings

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FirstLoadTest {
    @Test
    fun firstLaunchShowsChoiceForNewAndExistingGamesAlike() {
        // No v2 record: screen shows whether the game is brand new
        // or already had settings before the update. Nothing is
        // recorded silently anymore.
        for (label in listOf("inherit", "speed", "quality", "custom", "battery")) {
            val decision =
                FirstLoadLogic.decide(
                    record = null,
                    presetLabel = label,
                    tier = "standard",
                    fingerprint = "fp1",
                )
            assertTrue(label, decision.show)
            assertEquals(FirstLoadReason.FIRST_LAUNCH, decision.reason)
        }
    }

    @Test
    fun laterLaunchesWithNothingChangedDoNotShow() {
        val record = FirstLoadRecord("balanced", "high", "fp1", "balanced")
        val decision = FirstLoadLogic.decide(record, "balanced", "high", "fp1")
        assertFalse(decision.show)
        assertNull(decision.reason)
    }

    @Test
    fun presetOrHardwareChangeReshowsWithReason() {
        val record = FirstLoadRecord("balanced", "high", "fp1", "balanced")
        val preset = FirstLoadLogic.decide(record, "quality", "high", "fp1")
        assertTrue(preset.show)
        assertEquals(FirstLoadReason.PRESET_CHANGED, preset.reason)
        val hardware = FirstLoadLogic.decide(record, "balanced", "standard", "fp2")
        assertTrue(hardware.show)
        assertEquals(FirstLoadReason.HARDWARE_CHANGED, hardware.reason)
    }

    @Test
    fun choicesDefaultToAutoExceptCustomKeepCurrent() {
        val (chips, default) = FirstLoadLogic.choicesFor("speed")
        assertEquals(listOf("inherit", "speed", "balanced", "quality", "battery"), chips)
        assertEquals("inherit", default)
        for (label in listOf("custom")) {
            val (keepChips, keepDefault) = FirstLoadLogic.choicesFor(label)
            assertEquals(FirstLoadLogic.KEEP_CURRENT, keepChips.first())
            assertEquals(FirstLoadLogic.KEEP_CURRENT, keepDefault)
            assertTrue(keepChips.containsAll(FirstLoadLogic.choiceKeys))
        }
    }

    @Test
    fun recordRoundTripsAndFlagKeyIsPerGame() {
        val record = FirstLoadRecord("custom", "standard", "fp1", null)
        assertEquals(record, FirstLoadRecord.decode(record.encode()))
        assertNull(FirstLoadRecord.decode(null))
        assertNull(FirstLoadRecord.decode(""))
        assertTrue(
            FirstLoadLogic.preferenceKey("ps2_disc|a.iso") !=
                FirstLoadLogic.preferenceKey("ps2_disc|b.iso"),
        )
    }

    @Test
    fun ps2ChangeListNamesWhatIsActuallyApplied() {
        val bundle = Ps2Graphics.bundles.getValue("speed")
        val graphics =
            Ps2Graphics(
                scale = bundle.scale,
                adaptiveOutput = bundle.adaptiveOutput,
                textureFiltering = bundle.textureFiltering,
                trilinearFiltering = bundle.trilinearFiltering,
                blendingAccuracy = bundle.blendingAccuracy,
                anisotropicFiltering = bundle.anisotropicFiltering,
                fxaa = bundle.fxaa,
                dithering = bundle.dithering,
                mipmapping = bundle.mipmapping,
                eeCycleRate = bundle.eeCycleRate,
                eeCycleSkip = bundle.eeCycleSkip,
                mtvu = bundle.mtvu,
                instantVu1 = bundle.instantVu1,
                hwDownloadMode = bundle.hwDownloadMode,
                frameCap = bundle.frameCap,
                audioBuffer = bundle.audioBuffer,
            )
        val changes = FirstLoadLogic.ps2Changes("speed", graphics)
        // Short ticker: three plain lines, no settings dump.
        assertEquals(3, changes.size)
        // Plain outcomes only: no spec or settings jargon.
        assertTrue(changes[0].contains("Speed"))
        assertTrue(changes.none { "EE" in it || "OpenGL" in it || "blending" in it })
    }

    @Test
    fun profileChangeListIsPlainOutcomesOnly() {
        val changes =
            FirstLoadLogic.profileChanges(
                "balanced",
                720,
                listOf("ppsspp_internal_resolution" to "720x408"),
            )
        assertTrue(changes.contains("Preset: Balanced"))
        assertTrue(changes.size <= 3)
        assertTrue(changes.none { "720p" in it || "ppsspp" in it })
    }
}
