package com.pheremsicario.apexrgs.app.shared.settings

import android.content.SharedPreferences
import com.pheremsicario.apexrgs.lib.core.CoreVariable
import com.pheremsicario.apexrgs.lib.core.CoreVariablesManager
import com.pheremsicario.apexrgs.lib.library.CoreID
import com.pheremsicario.apexrgs.lib.library.ExposedSetting
import com.pheremsicario.apexrgs.lib.library.SystemCoreConfig
import com.pheremsicario.apexrgs.lib.library.SystemID
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import java.lang.reflect.Proxy

class PerformanceProfileTest {
    private val speed = PerformanceProfile.SPEED
    private val quality = PerformanceProfile.QUALITY
    private val balanced = PerformanceProfile.BALANCED

    @Test
    fun missingAndUnknownSelectionsKeepTheExistingSwitchBehavior() {
        for (value in listOf(null, "inherit", "unknown")) {
            assertEquals(PerformanceProfile.INHERIT, PerformanceProfile.resolve(value, false))
            assertEquals(balanced, PerformanceProfile.resolve(value, true))
        }
    }

    @Test
    fun consoleChoiceOverridesTheSwitchAndUsesSeparateKeys() {
        assertEquals(speed, PerformanceProfile.resolve("speed", false))
        assertEquals(quality, PerformanceProfile.resolve("quality", true))
        assertEquals(balanced, PerformanceProfile.resolve("balanced", false))
        val keys = PerformanceProfile.systems.map(PerformanceProfile::preferenceKey)
        assertEquals(
            setOf("psx", "ps2_disc", "n64", "psp", "gc", "dreamcast")
                .map { "performance_profile_$it" }
                .toSet(),
            keys.toSet(),
        )
    }

    @Test
    fun perGameProfileOverridesSystemAndFallsBackOnInherit() {
        assertEquals(speed, PerformanceProfile.resolveForGame("speed", "quality", false))
        assertEquals(quality, PerformanceProfile.resolveForGame("inherit", "quality", false))
        assertEquals(balanced, PerformanceProfile.resolveForGame(null, null, true))
        assertEquals(
            "performance_profile_psp_game_god_of_war",
            PerformanceProfile.gamePreferenceKey(SystemID.PSP, "God of War!"),
        )
    }

    @Test
    fun speedCapsTheSurfaceWithoutStretchingOrUpscaling() {
        val video = GameVideoSettings(speed, "crt", HDModeQuality.HIGH, true).resolve(false, 3)
        assertEquals(GameVideoSettings(speed, "smooth", null, false), video)
        assertEquals(960 to 540, video.fixedSurfaceSize(1920, 1080))
        assertEquals(540 to 960, video.fixedSurfaceSize(1080, 1920))
        assertEquals(720 to 540, video.fixedSurfaceSize(1600, 1200))
        assertEquals(960 to 432, video.fixedSurfaceSize(2400, 1080))
        assertNull(video.fixedSurfaceSize(320, 480))
        assertNull(video.fixedSurfaceSize(0, 720))
    }

    @Test
    fun qualityKeepsDisplaySettingsAndRemovesTheSurfaceLimit() {
        val video = GameVideoSettings(quality, "crt", HDModeQuality.HIGH, true)
        assertEquals(video, video.resolve(false, 3))
        assertNull(video.fixedSurfaceSize(3840, 2160))
    }

    @Test
    fun pspDefaultsAreIsolatedBetweenSessions() {
        val psp = config(CoreID.PPSSPP, CoreVariable("ppsspp_frame_duplication", "enabled"))
        val fast = speed.configure(psp)
        assertEquals("disabled", fast.option("ppsspp_frame_duplication"))
        assertEquals("disabled", fast.option("ppsspp_texture_anisotropic_filtering"))
        assertEquals("480x272", fast.option("ppsspp_internal_resolution"))
        assertEquals(1, fast.defaultSettings.count { it.key == "ppsspp_frame_duplication" })
        assertEquals("960x544", quality.configure(psp).option("ppsspp_internal_resolution"))
        assertEquals("enabled", psp.option("ppsspp_frame_duplication"))
        assertEquals("720x408", balanced.configure(psp).option("ppsspp_internal_resolution"))
        assertSame(psp, PerformanceProfile.INHERIT.configure(psp))
    }

    @Test
    fun n64PreservesFrameDuplicationAndUsesTheLightweightFilterOnlyForSpeed() {
        val n64 = config(CoreID.MUPEN64_PLUS_NEXT, CoreVariable("mupen64plus-FrameDuping", "True"))
        val fast = speed.configure(n64)
        assertEquals("True", fast.option("mupen64plus-FrameDuping"))
        assertEquals("False", fast.option("mupen64plus-HybridFilter"))
        assertEquals("320x240", fast.option("mupen64plus-43screensize"))
        assertEquals("640x480", balanced.configure(n64).option("mupen64plus-43screensize"))
        assertEquals("True", balanced.configure(n64).option("mupen64plus-HybridFilter"))
        assertEquals("640x480", quality.configure(n64).option("mupen64plus-43screensize"))
        assertNull(quality.configure(n64).option("mupen64plus-HybridFilter"))
    }

    @Test
    fun dolphinProfilesUseSeparateResolutionSettings() {
        val dolphin = config(CoreID.DOLPHIN, CoreVariable("dolphin_efb_scale", "1"))
        assertEquals("1", speed.configure(dolphin).option("dolphin_efb_scale"))
        assertEquals("1.5", balanced.configure(dolphin).option("dolphin_efb_scale"))
        assertEquals("2", quality.configure(dolphin).option("dolphin_efb_scale"))
        assertEquals("0.80", speed.configure(dolphin).option("dolphin_cpu_clock_rate"))
        assertEquals("3", speed.configure(dolphin).option("dolphin_shader_compilation_mode"))
        assertEquals("0", speed.configure(dolphin).option("dolphin_anti_aliasing"))
        assertNull(quality.configure(dolphin).option("dolphin_cpu_clock_rate"))
        assertEquals("1", dolphin.option("dolphin_efb_scale"))
        assertEquals("performance_profile_gc", PerformanceProfile.preferenceKey(SystemID.GAMECUBE))
    }

    @Test
    fun dolphinSpeedClockIsInTheCoreAcceptedDecimalSetAndOthersSeedNone() {
        // Core values are decimal multipliers in 0.05 steps from
        // 0.05 to 3.00 (labels 5%..300%, default 1.00 = 100%).
        val accepted =
            (1..60).map {
                val v = it * 5
                "${v / 100}.${(v % 100).toString().padStart(2, '0')}"
            }
        assertTrue("1.00" in accepted)
        val dolphin = config(CoreID.DOLPHIN, CoreVariable("dolphin_cpu_clock_rate", "1.00"))
        val speedClock = speed.configure(dolphin).option("dolphin_cpu_clock_rate")
        assertEquals("0.80", speedClock)
        assertTrue(speedClock in accepted)
        // Only Speed underclocks; Balanced/Quality/battery-saver
        // never seed a clock the player did not choose.
        assertNull(balanced.configure(dolphin).option("dolphin_cpu_clock_rate")?.takeIf { it != "1.00" })
        assertEquals("1.00", quality.configure(dolphin).option("dolphin_cpu_clock_rate"))
        assertEquals(
            "1.00",
            quality.configure(dolphin, batterySaver = true).option("dolphin_cpu_clock_rate"),
        )
    }

    @Test
    fun savedClockOptionsReachTheCoreAndBeatProfileSeeds() =
        runBlocking {
            // One saved clock per plumbing path: Dolphin (manager
            // special-case), FBNeo (plain merge), PPSSPP extra
            // (frameskip special-case must not drop it), Flycast
            // SH4 (sanitize pass-through), PSX (sanitize known key).
            val saved =
                mutableMapOf<String, Any?>(
                    CoreVariablesManager.computeSharedPreferenceKey(
                        "dolphin_cpu_clock_rate",
                        SystemID.GAMECUBE.dbname,
                    ) to "0.60",
                    CoreVariablesManager.computeSharedPreferenceKey(
                        "fbneo-cpu-speed-adjust",
                        SystemID.FBNEO.dbname,
                    ) to "150%",
                    CoreVariablesManager.computeSharedPreferenceKey(
                        "ppsspp_locked_cpu_speed",
                        SystemID.PSP.dbname,
                    ) to "333MHz",
                    CoreVariablesManager.computeSharedPreferenceKey(
                        "reicast_sh4clock",
                        SystemID.DREAMCAST.dbname,
                    ) to "220MHz",
                    CoreVariablesManager.computeSharedPreferenceKey(
                        "pcsx_rearmed_psxclock",
                        SystemID.PSX.dbname,
                    ) to "70",
                )
            val prefs =
                Proxy.newProxyInstance(
                    javaClass.classLoader,
                    arrayOf(SharedPreferences::class.java),
                ) { _, method, _ ->
                    check(method.name == "getAll")
                    saved.toMap()
                } as SharedPreferences
            val manager = CoreVariablesManager { prefs }

            suspend fun options(
                system: SystemID,
                core: CoreID,
                session: SystemCoreConfig = config(core),
            ) = manager.getOptionsForCore(system, session).associate { it.key to it.value }

            // Saved 0.60 beats the Speed profile's 0.80 seed.
            val dolphinSession =
                speed.configure(config(CoreID.DOLPHIN, CoreVariable("dolphin_efb_scale", "1")))
            assertEquals(
                "0.60",
                options(SystemID.GAMECUBE, CoreID.DOLPHIN, dolphinSession)["dolphin_cpu_clock_rate"],
            )
            assertEquals("150%", options(SystemID.FBNEO, CoreID.FBNEO)["fbneo-cpu-speed-adjust"])
            assertEquals("333MHz", options(SystemID.PSP, CoreID.PPSSPP)["ppsspp_locked_cpu_speed"])
            assertEquals("220MHz", options(SystemID.DREAMCAST, CoreID.FLYCAST)["reicast_sh4clock"])
            assertEquals("70", options(SystemID.PSX, CoreID.PCSX_REARMED)["pcsx_rearmed_psxclock"])
        }

    @Test
    fun savedCoreOptionsWinOnLoadAndAfterMenuChanges() =
        runBlocking {
            val key = "ppsspp_internal_resolution"
            val prefKey = CoreVariablesManager.computeSharedPreferenceKey(key, SystemID.PSP.dbname)
            val saved = mutableMapOf(prefKey to "1440x816")
            val prefs =
                Proxy.newProxyInstance(
                    javaClass.classLoader,
                    arrayOf(SharedPreferences::class.java),
                ) { _, method, _ ->
                    check(method.name == "getAll")
                    saved.toMap()
                } as SharedPreferences
            val manager = CoreVariablesManager { prefs }
            val psp = config(CoreID.PPSSPP).copy(exposedAdvancedSettings = listOf(ExposedSetting(key, 0)))
            val session = speed.configure(psp)

            suspend fun options() = manager.getOptionsForCore(SystemID.PSP, session).associate { it.key to it.value }

            assertEquals("1440x816", options()[key])
            saved[prefKey] = "960x544"
            assertEquals("960x544", options()[key])
            assertEquals("disabled", options()["ppsspp_frame_duplication"])
            saved.clear()
            assertEquals("480x272", options()[key])
        }

    private fun config(
        id: CoreID,
        vararg defaults: CoreVariable,
    ) = SystemCoreConfig(id, hashMapOf(), defaultSettings = defaults.toList())

    private fun SystemCoreConfig.option(key: String) = defaultSettings.singleOrNull { it.key == key }?.value

    @Test
    fun dreamcastBatterySaverReducesGraphicsAndPreservesTimingAndAudio() {
        val dc = config(CoreID.FLYCAST, CoreVariable("reicast_vblank_pacing", "enabled"))
        for (profile in PerformanceProfile.entries) {
            val original = profile.configure(dc)
            val saver = profile.configure(dc, batterySaver = true)
            assertEquals("640x480", saver.option("reicast_internal_resolution"))
            assertEquals("off", saver.option("reicast_anisotropic_filtering"))
            assertEquals("enabled", saver.option("reicast_vblank_pacing"))
            assertEquals(original.option("reicast_auto_skip_frame"), saver.option("reicast_auto_skip_frame"))
            assertEquals(original.option("reicast_enable_dsp"), saver.option("reicast_enable_dsp"))
            assertEquals(original.option("reicast_threaded_rendering"), saver.option("reicast_threaded_rendering"))
        }
        assertEquals("1280x960", quality.configure(dc).option("reicast_internal_resolution"))
    }

    @Test
    fun batterySaverDoesNotForceSpeedProfileClocksOrFrameSkipping() {
        val gameCube = quality.configure(config(CoreID.DOLPHIN), batterySaver = true)
        assertEquals("1", gameCube.option("dolphin_efb_scale"))
        assertNull(gameCube.option("dolphin_cpu_clock_rate"))
        val psp = quality.configure(config(CoreID.PPSSPP), batterySaver = true)
        assertEquals("480x272", psp.option("ppsspp_internal_resolution"))
        assertNull(psp.option("ppsspp_frame_duplication"))
        val snes = config(CoreID.SNES9X)
        assertSame(snes, PerformanceProfile.INHERIT.configure(snes, batterySaver = true))
    }

    @Test
    fun flycastProfilesUseNativeSpeedAndQualityResolution() {
        val dc = config(CoreID.FLYCAST, CoreVariable("reicast_vblank_pacing", "enabled"))
        for (profile in PerformanceProfile.values()) {
            assertEquals("enabled", profile.configure(dc).option("reicast_vblank_pacing"))
        }
        val fast = speed.configure(dc)
        assertEquals("640x480", fast.option("reicast_internal_resolution"))
        assertEquals("per-strip (fast, least accurate)", fast.option("reicast_alpha_sorting"))
        assertEquals("some", fast.option("reicast_auto_skip_frame"))
        assertEquals("disabled", fast.option("reicast_enable_dsp"))
        val mid = balanced.configure(dc)
        assertEquals("640x480", mid.option("reicast_internal_resolution"))
        assertEquals("per-triangle (normal)", mid.option("reicast_alpha_sorting"))
        assertEquals("enabled", mid.option("reicast_enable_dsp"))
        val pretty = quality.configure(dc)
        assertEquals("1280x960", pretty.option("reicast_internal_resolution"))
        assertEquals("8", pretty.option("reicast_anisotropic_filtering"))
        assertEquals(
            "performance_profile_dreamcast",
            PerformanceProfile.preferenceKey(SystemID.DREAMCAST),
        )
        assertTrue(SystemID.DREAMCAST in PerformanceProfile.systems)
    }

    @Test
    fun psxProfilesSetDrcAndNeverOverclock() {
        val psx = config(CoreID.PCSX_REARMED)
        val fast = speed.configure(psx)
        assertEquals("enabled", fast.option("pcsx_rearmed_drc"))
        assertEquals("disabled", fast.option("pcsx_rearmed_neon_enhancement_enable"))
        assertEquals("disabled", fast.option("pcsx_rearmed_dithering"))
        assertEquals("auto", fast.option("pcsx_rearmed_psxclock"))
        val mid = balanced.configure(psx)
        assertEquals("enabled", mid.option("pcsx_rearmed_drc"))
        assertEquals("disabled", mid.option("pcsx_rearmed_neon_enhancement_enable"))
        assertEquals("enabled", mid.option("pcsx_rearmed_dithering"))
        val pretty = quality.configure(psx)
        assertEquals("enabled", pretty.option("pcsx_rearmed_neon_enhancement_enable"))
        assertEquals("auto", pretty.option("pcsx_rearmed_psxclock"))
    }
}
