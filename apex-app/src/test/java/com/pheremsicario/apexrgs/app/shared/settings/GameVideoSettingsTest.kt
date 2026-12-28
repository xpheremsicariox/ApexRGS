package com.pheremsicario.apexrgs.app.shared.settings

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class GameVideoSettingsTest {
    private val auto = GameVideoSettings(PerformanceProfile.INHERIT, "auto", null, false)
    private val performance = auto.copy(profile = PerformanceProfile.BALANCED)

    @Test
    fun automaticFilterOnlySimplifiesOnConstrainedDevices() {
        assertEquals("smooth", auto.resolve(lowRam = true, glesVersion = 3).screenFilter)
        assertEquals("smooth", auto.resolve(lowRam = false, glesVersion = 2).screenFilter)
        assertEquals(auto, auto.resolve(lowRam = false, glesVersion = 3))
    }

    @Test
    fun explicitFiltersAndBackgroundArePreserved() {
        for (filter in listOf("lcd", "crt", "sharp", "smooth")) {
            val custom = auto.copy(screenFilter = filter, immersiveMode = true)
            assertEquals(custom, custom.resolve(lowRam = true, glesVersion = 2))
        }
    }

    @Test
    fun hdQualityStillRespectsGlesSupport() {
        val hd = auto.copy(hdQuality = HDModeQuality.HIGH)
        assertEquals(hd, hd.resolve(lowRam = true, glesVersion = 3))
        assertEquals(HDModeQuality.LOW, hd.resolve(lowRam = false, glesVersion = 2).hdQuality)
    }

    @Test
    fun performanceModeTemporarilyOverridesEffects() {
        val custom = GameVideoSettings(PerformanceProfile.INHERIT, "crt", HDModeQuality.HIGH, true)
        val fast = custom.copy(profile = PerformanceProfile.BALANCED).resolve(lowRam = false, glesVersion = 3)
        assertEquals(performance.copy(screenFilter = "smooth"), fast)
        assertEquals(custom, custom.resolve(lowRam = false, glesVersion = 3))
    }

    @Test
    fun batterySaverCapsAllProfilesWithoutChangingTheirSavedEffects() {
        for (profile in PerformanceProfile.entries) {
            val saved = GameVideoSettings(profile, "crt", HDModeQuality.HIGH, true)
            val video = saved.copy(batterySaver = true).resolve(lowRam = false, glesVersion = 3)
            assertEquals(profile, video.profile)
            assertEquals("smooth", video.screenFilter)
            assertNull(video.hdQuality)
            assertEquals(false, video.immersiveMode)
            assertEquals(960 to 540, video.fixedSurfaceSize(1920, 1080))
            assertEquals(540 to 960, video.fixedSurfaceSize(1080, 1920))
            assertEquals(960 to 430, video.fixedSurfaceSize(1604, 720))
            assertNull(video.fixedSurfaceSize(640, 480))
            assertEquals(profile.maxHeight, saved.maxSurfaceHeight)
            assertEquals(HDModeQuality.HIGH, saved.hdQuality)
        }
    }

    @Test
    fun surfaceFits720pInBothOrientationsWithoutStretching() {
        assertEquals(1280 to 720, performance.fixedSurfaceSize(1920, 1080))
        assertEquals(720 to 1280, performance.fixedSurfaceSize(2160, 3840))
        assertEquals(1280 to 576, performance.fixedSurfaceSize(2400, 1080))
        assertEquals(960 to 720, performance.fixedSurfaceSize(1600, 1200))
        assertEquals(720 to 720, performance.fixedSurfaceSize(1024, 1024))
    }

    @Test
    fun fixedSurfaceEdgesAreEven() {
        // Mike's Moto G portrait view at SPEED profile produced
        // 431x960 before; EGL/GS surfaces stay even-edged now.
        val speed = auto.copy(profile = PerformanceProfile.SPEED)
        assertEquals(430 to 960, speed.fixedSurfaceSize(718, 1600))
        assertEquals(960 to 430, speed.fixedSurfaceSize(1600, 718))
    }

    @Test
    fun ps2SurfaceCapOverrideShrinksPortraitSurface() {
        // SCES-53133 SIGSEGV: 430x960 portrait slipped past the
        // 540 SPEED cap because the long edge is exactly 960.
        val ps2 = auto.copy(profile = PerformanceProfile.SPEED, surfaceCapOverride = 448)
        assertEquals(448, ps2.maxSurfaceHeight)
        assertEquals(356 to 796, ps2.fixedSurfaceSize(430, 960))
        assertEquals(796 to 356, ps2.fixedSurfaceSize(960, 430))
    }

    @Test
    fun smallerWindowsAndNormalModeUseLayoutSize() {
        assertNull(auto.fixedSurfaceSize(3840, 2160))
        assertNull(performance.fixedSurfaceSize(1280, 720))
        assertNull(performance.fixedSurfaceSize(480, 640))
        assertNull(performance.fixedSurfaceSize(0, 1080))
        assertNull(performance.fixedSurfaceSize(1920, 0))
    }
}
