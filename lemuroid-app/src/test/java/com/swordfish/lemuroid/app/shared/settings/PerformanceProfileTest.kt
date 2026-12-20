package com.swordfish.lemuroid.app.shared.settings

import android.content.SharedPreferences
import com.swordfish.lemuroid.lib.core.CoreVariable
import com.swordfish.lemuroid.lib.core.CoreVariablesManager
import com.swordfish.lemuroid.lib.library.CoreID
import com.swordfish.lemuroid.lib.library.ExposedSetting
import com.swordfish.lemuroid.lib.library.SystemCoreConfig
import com.swordfish.lemuroid.lib.library.SystemID
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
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
        assertEquals(setOf("n64", "psp", "nds", "3ds").map { "performance_profile_$it" }.toSet(), keys.toSet())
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
        assertEquals("enabled", fast.option("ppsspp_auto_frameskip"))
        assertEquals("1", fast.option("ppsspp_frameskip"))
        assertNull(quality.configure(psp).option("ppsspp_auto_frameskip"))
        assertNull(balanced.configure(psp).option("ppsspp_frameskip"))
        assertEquals(1, fast.defaultSettings.count { it.key == "ppsspp_frame_duplication" })
        assertEquals("960x544", quality.configure(psp).option("ppsspp_internal_resolution"))
        assertEquals("enabled", psp.option("ppsspp_frame_duplication"))
        assertSame(psp, balanced.configure(psp))
        assertSame(psp, PerformanceProfile.INHERIT.configure(psp))
    }

    @Test
    fun n64PreservesFrameDuplicationAndUsesTheLightweightFilterOnlyForSpeed() {
        val n64 = config(CoreID.MUPEN64_PLUS_NEXT, CoreVariable("mupen64plus-FrameDuping", "True"))
        val fast = speed.configure(n64)
        assertEquals("True", fast.option("mupen64plus-FrameDuping"))
        assertEquals("False", fast.option("mupen64plus-HybridFilter"))
        assertEquals("320x240", fast.option("mupen64plus-43screensize"))
        assertEquals("640x480", quality.configure(n64).option("mupen64plus-43screensize"))
        assertNull(quality.configure(n64).option("mupen64plus-HybridFilter"))
    }

    @Test
    fun dsDefaultsStaySpecificToTheSelectedEmulator() {
        val ds =
            config(
                CoreID.DESMUME,
                CoreVariable("desmume_frameskip", "1"),
                CoreVariable("desmume_pointer_type", "touch"),
            )
        assertEquals("2", speed.configure(ds).option("desmume_frameskip"))
        assertEquals("0", quality.configure(ds).option("desmume_frameskip"))
        assertEquals("touch", speed.configure(ds).option("desmume_pointer_type"))
        val melon = config(CoreID.MELONDS, CoreVariable("melonds_threaded_renderer", "enabled"))
        assertSame(melon, speed.configure(melon))
        assertSame(melon, quality.configure(melon))
    }

    @Test
    fun citraPreservesTouchAndUsesSupportedResolutionValues() {
        val citra = config(CoreID.CITRA, CoreVariable("citra_touch_touchscreen", "enabled"))
        assertEquals("1x (Native)", speed.configure(citra).option("citra_resolution_factor"))
        assertEquals("2x", quality.configure(citra).option("citra_resolution_factor"))
        assertEquals("enabled", quality.configure(citra).option("citra_touch_touchscreen"))
    }

    @Test
    fun savedCoreOptionsWinOnLoadAndAfterMenuChanges() =
        runBlocking {
            val key = "ppsspp_internal_resolution"
            val prefKey = CoreVariablesManager.computeSharedPreferenceKey(key, SystemID.PSP.dbname)
            val saved = mutableMapOf(prefKey to "1440x816")
            val manager = coreVariablesManager(saved)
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

    @Test
    fun pspManualFrameSkipChoicesReplaceTheWholeAutomaticPair() =
        runBlocking {
            val auto = "ppsspp_auto_frameskip"
            val skip = "ppsspp_frameskip"
            val saved = mutableMapOf<String, Any>()
            val manager = coreVariablesManager(saved)
            val config =
                config(CoreID.PPSSPP).copy(exposedSettings = listOf(ExposedSetting(auto, 0), ExposedSetting(skip, 0)))
            val session = speed.configure(config)

            suspend fun pair(): Pair<String?, String?> {
                val options = manager.getOptionsForCore(SystemID.PSP, session).associate { it.key to it.value }
                return options[auto] to options[skip]
            }

            val autoKey = CoreVariablesManager.computeSharedPreferenceKey(auto, SystemID.PSP.dbname)
            val skipKey = CoreVariablesManager.computeSharedPreferenceKey(skip, SystemID.PSP.dbname)
            assertEquals("enabled" to "1", pair())
            saved[autoKey] = false
            assertEquals("disabled" to "disabled", pair())
            saved.clear()
            saved[skipKey] = "2"
            assertEquals("disabled" to "2", pair())
            saved[autoKey] = true
            assertEquals("enabled" to "2", pair())
            saved.clear()
            assertEquals("enabled" to "1", pair())
        }

    private fun coreVariablesManager(saved: Map<String, Any>): CoreVariablesManager {
        val prefs =
            Proxy.newProxyInstance(
                javaClass.classLoader,
                arrayOf(SharedPreferences::class.java),
            ) { _, method, _ ->
                check(method.name == "getAll")
                saved.toMap()
            } as SharedPreferences
        return CoreVariablesManager { prefs }
    }

    private fun config(
        id: CoreID,
        vararg defaults: CoreVariable,
    ) = SystemCoreConfig(id, hashMapOf(), defaultSettings = defaults.toList())

    private fun SystemCoreConfig.option(key: String) = defaultSettings.singleOrNull { it.key == key }?.value
}
