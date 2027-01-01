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
        assertEquals("Vulkan", Ps2Graphics.rendererFor("Vulkan", "unknown"))
        assertEquals("OpenGL", Ps2Graphics.rendererFor("inherit", "Vulkan"))
        val vulkan =
            Ps2Graphics("Vulkan", "auto", "auto")
                .variables(PerformanceProfile.BALANCED, false, 8).associate { it.key to it.value }
        assertEquals("Vulkan", vulkan["armsx2_renderer"])
        assertEquals("1x", vulkan["armsx2_upscale"])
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
            assertEquals("disabled", limited["armsx2_anisotropic_filtering"])
            assertFalse(limited.keys.any { "audio" in it || "sw_threads" in it })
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
    fun defaultsMatchCoreDefaultsAndExplicitChoicesWin() {
        val defaults = gl.variables(PerformanceProfile.BALANCED, false, 8).associate { it.key to it.value }
        assertEquals("Auto (4:3 / 3:2 progressive)", defaults["armsx2_aspect_ratio"])
        assertEquals("Automatic", defaults["armsx2_deinterlacing"])
        assertEquals("Bilinear (PS2)", defaults["armsx2_texture_filtering"])
        assertEquals("Automatic", defaults["armsx2_trilinear_filtering"])
        assertEquals("Basic", defaults["armsx2_blending_accuracy"])
        assertEquals("disabled", defaults["armsx2_anisotropic_filtering"])
        assertEquals("disabled", defaults["armsx2_fxaa"])
        assertEquals("Unscaled", defaults["armsx2_dithering"])
        assertEquals("enabled", defaults["armsx2_mipmapping"])
        assertEquals("100% (default)", defaults["armsx2_ee_cycle_rate"])
        assertEquals("disabled", defaults["armsx2_ee_cycle_skip"])
        assertEquals("enabled", defaults["armsx2_mtvu"])
        assertEquals("enabled", defaults["armsx2_instant_vu1"])
        assertEquals("Accurate", defaults["armsx2_hw_download_mode"])
        // Quality preset drives anisotropic with the value spelling the core accepts.
        val quality = gl.variables(PerformanceProfile.QUALITY, false, 8).associate { it.key to it.value }
        assertEquals("2x", quality["armsx2_anisotropic_filtering"])
        val custom =
            gl.copy(
                aspectRatio = "16:9",
                deinterlacing = "Bob TFF",
                textureFiltering = "Bilinear (Forced)",
                trilinearFiltering = "Trilinear (Forced)",
                blendingAccuracy = "Minimum",
                anisotropicFiltering = "4x",
                fxaa = true,
                dithering = "Off",
                mipmapping = false,
                eeCycleRate = "75%",
                eeCycleSkip = "mild",
                mtvu = false,
                instantVu1 = false,
                hwDownloadMode = "Disable Readbacks",
            ).variables(PerformanceProfile.BALANCED, false, 8).associate { it.key to it.value }
        assertEquals("16:9", custom["armsx2_aspect_ratio"])
        assertEquals("Bob TFF", custom["armsx2_deinterlacing"])
        assertEquals("Bilinear (Forced)", custom["armsx2_texture_filtering"])
        assertEquals("Trilinear (Forced)", custom["armsx2_trilinear_filtering"])
        assertEquals("Minimum", custom["armsx2_blending_accuracy"])
        assertEquals("4x", custom["armsx2_anisotropic_filtering"])
        assertEquals("enabled", custom["armsx2_fxaa"])
        assertEquals("Off", custom["armsx2_dithering"])
        assertEquals("disabled", custom["armsx2_mipmapping"])
        assertEquals("75%", custom["armsx2_ee_cycle_rate"])
        assertEquals("mild", custom["armsx2_ee_cycle_skip"])
        assertEquals("disabled", custom["armsx2_mtvu"])
        assertEquals("disabled", custom["armsx2_instant_vu1"])
        assertEquals("Disable Readbacks", custom["armsx2_hw_download_mode"])
        // Invalid saved values fall back to core defaults, never reach the core raw.
        val invalid =
            gl.copy(aspectRatio = "21:9", eeCycleRate = "42%", hwDownloadMode = "Fast")
                .variables(PerformanceProfile.BALANCED, false, 8).associate { it.key to it.value }
        assertEquals("Auto (4:3 / 3:2 progressive)", invalid["armsx2_aspect_ratio"])
        assertEquals("100% (default)", invalid["armsx2_ee_cycle_rate"])
        assertEquals("Accurate", invalid["armsx2_hw_download_mode"])
        // Per-game keys stay separate for the new options too.
        val keys = Ps2Graphics.Keys("ps2_disc|content://Games/A.iso")
        val other = Ps2Graphics.Keys("ps2_disc|content://Games/B.iso")
        assertNotEquals(keys.eeCycleRate, other.eeCycleRate)
        assertNotEquals(keys.aspectRatio, other.aspectRatio)
        assertNotEquals(keys.hwDownloadMode, other.hwDownloadMode)
    }

    @Test
    fun frameCapDefaultsNativeAndParsesOnly30Or60() {
        assertEquals(0, Ps2Graphics.frameCapFps(null))
        assertEquals(0, Ps2Graphics.frameCapFps("native"))
        assertEquals(0, Ps2Graphics.frameCapFps("45"))
        assertEquals(30, Ps2Graphics.frameCapFps("30"))
        assertEquals(60, Ps2Graphics.frameCapFps("60"))
        val keys = Ps2Graphics.Keys("ps2_disc|content://Games/A.iso")
        val other = Ps2Graphics.Keys("ps2_disc|content://Games/B.iso")
        assertNotEquals(keys.frameCap, other.frameCap)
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
