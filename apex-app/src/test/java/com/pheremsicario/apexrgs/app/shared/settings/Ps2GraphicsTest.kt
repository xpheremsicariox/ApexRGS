package com.pheremsicario.apexrgs.app.shared.settings

import com.pheremsicario.apexrgs.lib.core.CoreVariable
import com.pheremsicario.apexrgs.lib.core.CoreVariablesManager
import com.pheremsicario.apexrgs.lib.library.CoreID
import com.pheremsicario.apexrgs.lib.library.SystemCoreConfig
import com.pheremsicario.apexrgs.lib.library.SystemID
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class Ps2GraphicsTest {
    private val gl = Ps2Graphics("OpenGL", "auto", "auto")

    @Test
    fun lowRamAutoHonorsExplicitChoices() {
        fun resolve(
            game: String?,
            system: String?,
        ) = PerformanceProfile.resolveForGame(game, system, performanceMode = true, lowEndDefault = true)

        assertEquals(PerformanceProfile.SPEED, resolve("inherit", null))
        assertEquals(PerformanceProfile.BALANCED, resolve(null, "balanced"))
        assertEquals(PerformanceProfile.QUALITY, resolve("quality", "speed"))
    }

    @Test
    fun perGameChoicesStaySeparateAndInvalidRendererFallsBack() {
        val keys = Ps2Graphics.Keys("ps2_disc|content://Games/A-B.iso")
        val other = Ps2Graphics.Keys("ps2_disc|content://Games/A_B.iso")
        assertNotEquals(keys.profile, other.profile)
        assertNotEquals(keys.renderer, other.renderer)
        assertNotEquals(keys.scale, other.scale)
        assertNotEquals(keys.workers, other.workers)
        assertEquals("Software", Ps2Graphics.rendererFor("inherit", "Software"))
        assertEquals("OpenGL", Ps2Graphics.rendererFor("OpenGL", "Software"))
        assertEquals("OpenGL", Ps2Graphics.rendererFor("Vulkan", "unknown"))
    }

    @Test
    fun scaleAndFilteringFollowPresetAndCapsWithoutChangingClocks() {
        fun options(
            scale: String,
            profile: PerformanceProfile,
            saver: Boolean = false,
        ) = gl.copy(scale = scale).variables(profile, saver, 8).associate { it.key to it.value }
        val quality = PerformanceProfile.QUALITY
        assertEquals("2x", options("auto", quality)["armsx2_upscale"])
        assertEquals("2x", options("8x", quality)["armsx2_upscale"])
        assertEquals("1x", options("auto", PerformanceProfile.BALANCED)["armsx2_upscale"])
        for (scale in listOf("1x", "2x", "3x", "4x")) {
            assertEquals(scale, options(scale, quality)["armsx2_upscale"])
            assertEquals("1x", options(scale, PerformanceProfile.SPEED)["armsx2_upscale"])
            val limited = options(scale, quality, true)
            assertEquals("1x", limited["armsx2_upscale"])
            assertEquals("0", limited["armsx2_anisotropic_filtering"])
            assertFalse(limited.keys.any { "cycle" in it || "audio" in it || "sw_threads" in it })
        }
    }

    @Test
    fun softwareStaysNativeAndReservesCpuTime() {
        fun workers(
            request: String,
            cores: Int,
            saver: Boolean = false,
        ): String? {
            val vars =
                Ps2Graphics("Software", "4x", request)
                    .variables(PerformanceProfile.QUALITY, saver, cores).associate { it.key to it.value }
            assertEquals("1x", vars["armsx2_upscale"])
            assertFalse("armsx2_anisotropic_filtering" in vars)
            return vars["armsx2_sw_threads"]
        }
        assertEquals("1", workers("4", 2))
        assertEquals("2", workers("4", 4))
        assertEquals("4", workers("4", 8))
        assertEquals("2", workers("auto", 8))
        assertEquals("2", workers("99", 8))
        assertEquals("1", workers("4", 8, true))
    }

    @Test
    fun hotSurfaceRecoversOnlyOnceCool() {
        val video = GameVideoSettings(PerformanceProfile.QUALITY, "auto", null, false, ps2Graphics = gl)
        assertTrue(BatteryHeatGuard.reduceSurface(2, false))
        assertTrue(BatteryHeatGuard.reduceSurface(1, true))
        assertFalse(BatteryHeatGuard.reduceSurface(1, false))
        assertFalse(BatteryHeatGuard.reduceSurface(0, true))
        assertEquals(640 to 480, video.copy(batterySaver = true).fixedSurfaceSize(1440, 1080))
        assertEquals(null, video.fixedSurfaceSize(1440, 1080))
    }

    @Test
    fun sessionVariablesKeepSelectedBiosAndPerGameRenderer() =
        runBlocking {
            val options = gl.variables(PerformanceProfile.BALANCED, false, 8)
            val defaults = options + CoreVariable("armsx2_bios", "selected.bin")
            val config = SystemCoreConfig(CoreID.ARMSX2, hashMapOf(), defaultSettings = defaults)
            val manager = CoreVariablesManager { error("Must not load raw system overrides") }
            assertEquals(defaults, manager.getOptionsForCore(SystemID.PS2_DISC, config))
        }
}
