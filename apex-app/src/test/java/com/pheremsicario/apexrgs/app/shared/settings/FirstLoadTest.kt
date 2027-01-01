package com.pheremsicario.apexrgs.app.shared.settings

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FirstLoadTest {
    @Test
    fun firstLaunchOfNewGameShowsAndAutoApplies() {
        val decision =
            FirstLoadLogic.decide(
                record = null,
                hasExistingSettings = false,
                presetLabel = "inherit",
                tier = "standard",
                fingerprint = "fp1",
            )
        assertTrue(decision.show)
        assertEquals(FirstLoadReason.FIRST_LAUNCH, decision.reason)
        assertTrue(decision.autoApply)
    }

    @Test
    fun existingGameIsRecordedSilentlyNeverShownOrOverwritten() {
        val decision =
            FirstLoadLogic.decide(
                record = null,
                hasExistingSettings = true,
                presetLabel = "quality",
                tier = "high",
                fingerprint = "fp1",
            )
        assertFalse(decision.show)
        assertFalse(decision.autoApply)
        assertTrue(decision.recordSilently)
    }

    @Test
    fun laterLaunchesWithNothingChangedDoNotShow() {
        val record = FirstLoadRecord("balanced", "high", "fp1", "balanced")
        val decision = FirstLoadLogic.decide(record, true, "balanced", "high", "fp1")
        assertFalse(decision.show)
        assertNull(decision.reason)
        assertFalse(decision.autoApply)
        assertFalse(decision.recordSilently)
    }

    @Test
    fun presetChangeReshowsWithReasonAndNeverAutoApplies() {
        val record = FirstLoadRecord("balanced", "high", "fp1", "balanced")
        val decision = FirstLoadLogic.decide(record, true, "quality", "high", "fp1")
        assertTrue(decision.show)
        assertEquals(FirstLoadReason.PRESET_CHANGED, decision.reason)
        assertFalse(decision.autoApply)
    }

    @Test
    fun hardwareChangeReshowsAndReappliesOnlyWhileAutoPresetInEffect() {
        val autoRecord = FirstLoadRecord("speed", "standard", "fp1", "speed")
        val reapplied = FirstLoadLogic.decide(autoRecord, true, "speed", "high", "fp2")
        assertTrue(reapplied.show)
        assertEquals(FirstLoadReason.HARDWARE_CHANGED, reapplied.reason)
        assertTrue(reapplied.autoApply)

        // Player moved to their own preset: show the reason, touch nothing.
        val ownRecord = FirstLoadRecord("quality", "standard", "fp1", null)
        val untouched = FirstLoadLogic.decide(ownRecord, true, "quality", "high", "fp2")
        assertTrue(untouched.show)
        assertEquals(FirstLoadReason.HARDWARE_CHANGED, untouched.reason)
        assertFalse(untouched.autoApply)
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
        assertTrue(changes.contains("Preset: Speed"))
        assertTrue(changes.contains("Renderer: OpenGL"))
        assertTrue(changes.contains("Internal resolution: 1x"))
        assertTrue(changes.contains("Frame cap: 30"))
        assertTrue(changes.contains("EE cycle rate: 75%"))
        assertTrue(changes.contains("EE cycle skip: mild"))
        assertTrue(changes.contains("Audio buffer: large"))
    }

    @Test
    fun profileChangeListIsHonestAboutSavedOptionsWinning() {
        val changes =
            FirstLoadLogic.profileChanges(
                "balanced",
                720,
                listOf("ppsspp_internal_resolution" to "720x408"),
            )
        assertTrue(changes.contains("Preset: Balanced"))
        assertTrue(changes.contains("Display cap: 720p"))
        assertTrue(changes.contains("ppsspp_internal_resolution: 720x408"))
        assertTrue(changes.any { "Saved core options still win" in it })
    }
}
