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
    private val gl = Ps2Graphics("auto")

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
    fun perGameChoicesStaySeparateAndRendererResolvesDeterministically() {
        val keys = Ps2Graphics.Keys("ps2_disc|content://Games/A-B.iso")
        val other = Ps2Graphics.Keys("ps2_disc|content://Games/A_B.iso")
        assertNotEquals(keys.profile, other.profile)
        assertNotEquals(keys.scale, other.scale)
        assertNotEquals(keys.renderer, other.renderer)
        // Default Auto is safe OpenGL, with the real software-thread
        // option present at its core default.
        val vars = gl.variables(false).associate { it.key to it.value }
        assertEquals("OpenGL", vars["armsx2_renderer"])
        assertEquals("2", vars["armsx2_sw_threads"])
        assertEquals("disabled", vars["armsx2_show_fps"])
        assertEquals("enabled", vars["armsx2_fast_boot"])
        // Explicit picks apply exactly; same inputs, same output.
        for (choice in listOf("OpenGL", "Software")) {
            val picked =
                gl
                    .copy(rendererChoice = choice, swThreads = "4")
                    .variables(false)
                    .associate { it.key to it.value }
            assertEquals(choice, picked["armsx2_renderer"])
            assertEquals("4", picked["armsx2_sw_threads"])
        }
        // Vulkan saved while the frontend cannot negotiate it:
        // launches OpenGL, reason named, choice itself untouched.
        val vulkan = gl.copy(rendererChoice = "Vulkan", vulkanDevice = true)
        assertEquals("OpenGL", vulkan.resolvedRenderer().applied)
        assertTrue("frontend" in vulkan.resolvedRenderer().reason)
        assertEquals(
            "OpenGL",
            vulkan.variables(false).single { it.key == "armsx2_renderer" }.value,
        )
        // Auto never picks Vulkan on Mali-G57 class, even with a
        // Vulkan-capable frontend; stronger GPUs may.
        assertEquals(
            "OpenGL",
            Ps2Graphics.resolveRenderer("auto", "Mali-G57 MC2", true, frontendVulkan = true).applied,
        )
        assertEquals(
            "Vulkan",
            Ps2Graphics.resolveRenderer("auto", "Adreno (TM) 730", true, frontendVulkan = true).applied,
        )
        assertEquals(
            "Vulkan",
            Ps2Graphics.resolveRenderer("Vulkan", "Mali-G57 MC2", true, frontendVulkan = true).applied,
        )
        assertEquals(
            "OpenGL",
            Ps2Graphics.resolveRenderer("Vulkan", "Adreno (TM) 730", false, frontendVulkan = true).applied,
        )
        // Invalid saved values fall back, never reach the core raw.
        val invalid =
            gl
                .copy(rendererChoice = "Metal", swThreads = "9")
                .variables(false)
                .associate { it.key to it.value }
        assertEquals("OpenGL", invalid["armsx2_renderer"])
        assertEquals("2", invalid["armsx2_sw_threads"])
    }

    @Test
    fun materializedRowsLaunchAsSavedAndOnlySafetyOverlayCaps() {
        fun options(
            scale: String,
            saver: Boolean = false,
        ) = gl.copy(scale = scale).variables(saver).associate { it.key to it.value }
        // No profile forcing: the saved scale is the launch scale.
        for (scale in listOf("1x", "2x", "3x", "4x")) {
            assertEquals(if (scale == "1x") "1x (native)" else scale, options(scale)["armsx2_upscale"])
            val limited = options(scale, true)
            assertEquals("1x (native)", limited["armsx2_upscale"])
            assertEquals("disabled", limited["armsx2_anisotropic_filtering"])
            assertFalse(limited.keys.any { "audio" in it })
        }
        assertEquals("1x (native)", options("auto")["armsx2_upscale"])
        assertEquals("1x (native)", options("8x")["armsx2_upscale"])
        // Legacy auto rows keep the old profile-driven outcome in
        // memory only, until a preset or row tap materializes them.
        assertEquals("2x", Ps2Graphics.legacyScale("quality", "auto"))
        assertEquals("1x", Ps2Graphics.legacyScale("speed", null))
        assertEquals("3x", Ps2Graphics.legacyScale("speed", "3x"))
        assertEquals("2x", Ps2Graphics.legacyAnisotropic("quality", "auto"))
        assertEquals("disabled", Ps2Graphics.legacyAnisotropic("balanced", null))
        assertEquals("4x", Ps2Graphics.legacyAnisotropic("speed", "4x"))
    }

    @Test
    fun defaultsMatchCoreDefaultsAndExplicitChoicesWin() {
        val defaults = gl.variables(false).associate { it.key to it.value }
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
        val custom =
            gl
                .copy(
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
                ).variables(false)
                .associate { it.key to it.value }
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
            gl
                .copy(aspectRatio = "21:9", eeCycleRate = "42%", hwDownloadMode = "Fast")
                .variables(false)
                .associate { it.key to it.value }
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
    fun eeClockValuesAreExactlyTheCoreAcceptedSetsAndAllMapThrough() {
        // docs.libretro.com/library/armsx2 option values, verbatim.
        assertEquals(
            listOf("50%", "60%", "75%", "100% (default)", "130%", "180%", "300%"),
            Ps2Graphics.eeCycleRates,
        )
        assertEquals(
            listOf("disabled", "mild", "moderate", "maximum"),
            Ps2Graphics.eeCycleSkips,
        )
        for (rate in Ps2Graphics.eeCycleRates) {
            val vars = gl.copy(eeCycleRate = rate).variables(false).associate { it.key to it.value }
            assertEquals(rate, vars["armsx2_ee_cycle_rate"])
        }
        for (skip in Ps2Graphics.eeCycleSkips) {
            val vars = gl.copy(eeCycleSkip = skip).variables(false).associate { it.key to it.value }
            assertEquals(skip, vars["armsx2_ee_cycle_skip"])
        }
        // Every preset bundle stays inside the core-accepted sets,
        // and an invalid saved skip falls back, never reaches raw.
        for (bundle in Ps2Graphics.bundles.values) {
            assertTrue(bundle.eeCycleRate in Ps2Graphics.eeCycleRates)
            assertTrue(bundle.eeCycleSkip in Ps2Graphics.eeCycleSkips)
        }
        val invalid =
            gl.copy(eeCycleSkip = "extreme").variables(false).associate { it.key to it.value }
        assertEquals("disabled", invalid["armsx2_ee_cycle_skip"])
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
    fun sessionVariablesKeepSelectedBiosAndRendererBoundary() =
        runBlocking {
            val options = gl.variables(false)
            val defaults = options + CoreVariable("armsx2_bios", "selected.bin")
            val config = SystemCoreConfig(CoreID.ARMSX2, hashMapOf(), defaultSettings = defaults)
            val manager = CoreVariablesManager { error("Must not load raw system overrides") }
            assertEquals(defaults, manager.getOptionsForCore(SystemID.PS2_DISC, config))
            // Software and sw_threads pass through exactly. Vulkan
            // stops at the frontend boundary (no Vulkan context
            // negotiation yet) and launches OpenGL; unknown values
            // fall back to OpenGL too.
            for (
            (saved, applied) in
            listOf("Software" to "Software", "Vulkan" to "OpenGL", "Metal" to "OpenGL")
            ) {
                val config =
                    SystemCoreConfig(
                        CoreID.ARMSX2,
                        hashMapOf(),
                        defaultSettings =
                            listOf(
                                CoreVariable("armsx2_renderer", saved),
                                CoreVariable("armsx2_sw_threads", "4"),
                                CoreVariable("armsx2_bios", "selected.bin"),
                            ),
                    )
                val options = manager.getOptionsForCore(SystemID.PS2_DISC, config)
                assertEquals(applied, options.single { it.key == "armsx2_renderer" }.value)
                assertEquals("4", options.single { it.key == "armsx2_sw_threads" }.value)
                assertEquals("selected.bin", options.single { it.key == "armsx2_bios" }.value)
            }
            // No renderer in the config still launches on OpenGL.
            val bare =
                SystemCoreConfig(
                    CoreID.ARMSX2,
                    hashMapOf(),
                    defaultSettings = listOf(CoreVariable("armsx2_bios", "selected.bin")),
                )
            val bareOptions = manager.getOptionsForCore(SystemID.PS2_DISC, bare)
            assertEquals("OpenGL", bareOptions.single { it.key == "armsx2_renderer" }.value)
        }

    @Test
    fun presetTableMatchesTheAgreedBundles() {
        val battery = Ps2Graphics.bundles.getValue(Ps2Graphics.BATTERY)
        assertEquals("1x", battery.scale)
        assertEquals("Minimum", battery.blendingAccuracy)
        assertEquals("disabled", battery.anisotropicFiltering)
        assertEquals("75%", battery.eeCycleRate)
        assertEquals("mild", battery.eeCycleSkip)
        assertEquals("Disable Readbacks", battery.hwDownloadMode)
        assertEquals("30", battery.frameCap)
        assertEquals("Bilinear (PS2)", battery.textureFiltering)
        assertEquals("Automatic", battery.trilinearFiltering)
        assertFalse(battery.fxaa)
        assertEquals("Unscaled", battery.dithering)
        assertTrue(battery.mipmapping)
        assertFalse(battery.adaptiveOutput)
        assertEquals("large", battery.audioBuffer)

        val speed = Ps2Graphics.bundles.getValue("speed")
        // Real core levers: Minimum blending + no readback copy.
        // EE stays 100% and no presentation cap (its snapshot copy
        // costs GPU on Mali), so Speed visibly differs at launch.
        assertEquals("Disable Readbacks", speed.hwDownloadMode)
        assertEquals("Minimum", speed.blendingAccuracy)
        assertEquals("native", speed.frameCap)
        assertEquals("100% (default)", speed.eeCycleRate)
        assertEquals("disabled", speed.eeCycleSkip)
        assertTrue(speed.adaptiveOutput)
        assertEquals("large", speed.audioBuffer)
        assertEquals(
            battery.copy(
                adaptiveOutput = true,
                eeCycleRate = "100% (default)",
                eeCycleSkip = "disabled",
                frameCap = "native",
            ),
            speed,
        )

        val balanced = Ps2Graphics.bundles.getValue("balanced")
        assertEquals("1x", balanced.scale)
        assertEquals("Basic", balanced.blendingAccuracy)
        assertEquals("2x", balanced.anisotropicFiltering)
        assertEquals("100% (default)", balanced.eeCycleRate)
        assertEquals("disabled", balanced.eeCycleSkip)
        assertEquals("Accurate", balanced.hwDownloadMode)
        assertEquals("native", balanced.frameCap)
        assertEquals("Automatic", balanced.trilinearFiltering)
        assertFalse(balanced.fxaa)
        assertEquals("Unscaled", balanced.dithering)
        assertTrue(balanced.adaptiveOutput)
        assertEquals("standard", balanced.audioBuffer)

        val quality = Ps2Graphics.bundles.getValue("quality")
        assertEquals("2x", quality.scale)
        assertEquals("Medium", quality.blendingAccuracy)
        assertEquals("4x", quality.anisotropicFiltering)
        assertTrue(quality.fxaa)
        assertFalse(quality.adaptiveOutput)
        assertEquals("standard", quality.audioBuffer)

        for (bundle in Ps2Graphics.bundles.values) {
            assertTrue(bundle.mtvu)
            assertTrue(bundle.instantVu1)
            assertTrue(bundle.mipmapping)
            assertEquals("Bilinear (PS2)", bundle.textureFiltering)
        }
        // Renderer/aspect/widescreen are never preset-owned.
        assertFalse(Ps2Graphics.bundles.values.any { "aspect" in it.fieldMap().keys.joinToString() })
        assertFalse(Ps2Graphics.bundles.values.any { "renderer" in it.fieldMap().keys.joinToString() })
    }

    @Test
    fun manualTweakDerivesCustomAndMatchingBundleRestoresLabel() {
        val balanced = Ps2Graphics.bundles.getValue("balanced").fieldMap()
        assertEquals(
            "balanced",
            Ps2Graphics.deriveLabel("balanced", balanced, balanced.keys),
        )
        val tweaked = balanced + ("scale" to "2x")
        assertEquals(
            Ps2Graphics.CUSTOM,
            Ps2Graphics.deriveLabel("balanced", tweaked, tweaked.keys),
        )
        assertEquals(
            "balanced",
            Ps2Graphics.deriveBase("balanced", "balanced", Ps2Graphics.CUSTOM),
        )
        // Tweaking back onto a bundle restores its label, even a
        // different preset than the base.
        val quality = Ps2Graphics.bundles.getValue("quality").fieldMap()
        assertEquals(
            "quality",
            Ps2Graphics.deriveLabel(Ps2Graphics.CUSTOM, quality, quality.keys),
        )
        // Tuning from Auto is Custom based on inherit, so surface
        // caps stay Auto.
        assertEquals(
            Ps2Graphics.CUSTOM,
            Ps2Graphics.deriveLabel("inherit", tweaked, tweaked.keys),
        )
        assertEquals(
            "inherit",
            Ps2Graphics.deriveBase("inherit", "inherit", Ps2Graphics.CUSTOM),
        )
        assertEquals(
            "inherit",
            Ps2Graphics.surfaceProfileKey(Ps2Graphics.CUSTOM, "inherit"),
        )
        assertEquals(
            Ps2Graphics.BATTERY,
            Ps2Graphics.surfaceProfileKey(Ps2Graphics.CUSTOM, Ps2Graphics.BATTERY),
        )
    }

    @Test
    fun legacyGamesAreNotRelabeledOrOverwrittenOnUpgrade() {
        // No owned rows saved: label stays whatever it was.
        val defaults = Ps2PresetStore.snapshot(FakePrefs(), Ps2Graphics.Keys("g")).first
        assertEquals(
            "balanced",
            Ps2Graphics.deriveLabel("balanced", defaults, emptySet()),
        )
        assertEquals(
            "inherit",
            Ps2Graphics.deriveLabel("inherit", defaults, emptySet()),
        )
        // A saved row that differs derives Custom; one that matches
        // the stored preset does not.
        val differing = defaults + ("eeCycleRate" to "75%")
        assertEquals(
            Ps2Graphics.CUSTOM,
            Ps2Graphics.deriveLabel("balanced", differing, setOf("eeCycleRate")),
        )
        val matching = defaults + ("scale" to "1x")
        assertEquals(
            "balanced",
            Ps2Graphics.deriveLabel("balanced", matching, setOf("scale")),
        )
    }

    @Test
    fun applyingPresetBatchWritesProfileBaseAndEveryOwnedRow() {
        val prefs = FakePrefs()
        val keys = Ps2Graphics.Keys("ps2_disc|content://Games/A.iso")
        assertTrue(Ps2PresetStore.apply(prefs, keys, "quality"))
        assertEquals("quality", prefs.getString(keys.profile, null))
        assertEquals("quality", prefs.getString(keys.presetBase, null))
        for (key in keys.ownedKeys()) {
            assertTrue("missing $key", prefs.contains(key))
        }
        val (values, present) = Ps2PresetStore.snapshot(prefs, keys)
        assertEquals(Ps2Graphics.bundles.getValue("quality").fieldMap(), values)
        assertEquals(values.keys, present)
        // Aspect ratio and renderer are not preset-owned and stay untouched.
        assertFalse(prefs.contains(keys.aspectRatio))
        prefs.edit().putString(keys.renderer, "Software").commit()
        // Auto writes only the label/base, rows stay as saved.
        assertTrue(Ps2PresetStore.apply(prefs, keys, "inherit"))
        assertEquals("inherit", prefs.getString(keys.profile, null))
        assertEquals("2x", prefs.getString(keys.scale, null))
        // Custom is derived, never applied.
        assertFalse(Ps2PresetStore.apply(prefs, keys, Ps2Graphics.CUSTOM))
        // A preset tap never flips the renderer choice.
        assertTrue(Ps2PresetStore.apply(prefs, keys, "speed"))
        assertEquals("Software", prefs.getString(keys.renderer, null))
    }

    @Test
    fun unsynchronizedDownloadIsNotSelectableAndLegacyRowsMigrate() {
        // Not a selectable value (Mali SIGSEGV); a legacy saved row
        // falls back to Accurate and never reaches the core raw.
        assertFalse("Unsynchronized" in Ps2Graphics.hwDownloadModes)
        val vars =
            gl
                .copy(hwDownloadMode = "Unsynchronized")
                .variables(false)
                .associate { it.key to it.value }
        assertEquals("Accurate", vars["armsx2_hw_download_mode"])

        // Old Speed bundle rows migrate to the current bundle.
        val prefs = FakePrefs()
        val keys = Ps2Graphics.Keys("ps2_disc|content://Games/A.iso")
        assertTrue(Ps2PresetStore.apply(prefs, keys, "speed"))
        prefs
            .edit()
            .putString(keys.trilinearFiltering, "Off")
            .putString(keys.dithering, "Off")
            .putString(keys.hwDownloadMode, "Disable Readbacks")
            .putString(keys.eeCycleRate, "75%")
            .putString(keys.eeCycleSkip, "mild")
            .putString(keys.blendingAccuracy, "Minimum")
            .commit()
        assertTrue(Ps2PresetStore.migrateLegacyPresetRows(prefs, keys))
        assertEquals("Automatic", prefs.getString(keys.trilinearFiltering, null))
        assertEquals("Unscaled", prefs.getString(keys.dithering, null))
        // Minimum/Disable/EE rows are the current Speed bundle now.
        assertEquals("Disable Readbacks", prefs.getString(keys.hwDownloadMode, null))
        assertEquals("75%", prefs.getString(keys.eeCycleRate, null))
        assertEquals("mild", prefs.getString(keys.eeCycleSkip, null))
        assertEquals("Minimum", prefs.getString(keys.blendingAccuracy, null))
        assertFalse(Ps2PresetStore.migrateLegacyPresetRows(prefs, keys))

        // Hand-tuned rows are never migrated.
        prefs
            .edit()
            .putString(keys.trilinearFiltering, "Off")
            .putString(keys.eeCycleRate, "50%")
            .commit()
        assertFalse(Ps2PresetStore.migrateLegacyPresetRows(prefs, keys))
        assertEquals("Off", prefs.getString(keys.trilinearFiltering, null))
    }

    @Test
    fun audioBufferMapsOntoLowLatencySwitchHonestly() {
        assertFalse(Ps2Graphics.audioLowLatency("large", globalLowLatency = true))
        assertFalse(Ps2Graphics.audioLowLatency("large", globalLowLatency = false))
        assertTrue(Ps2Graphics.audioLowLatency("low", globalLowLatency = false))
        assertTrue(Ps2Graphics.audioLowLatency("standard", globalLowLatency = true))
        assertFalse(Ps2Graphics.audioLowLatency("standard", globalLowLatency = false))
        assertTrue(Ps2Graphics.audioLowLatency(null, globalLowLatency = true))
        assertEquals(
            "large",
            Ps2Graphics.bundles.getValue(Ps2Graphics.BATTERY).audioBuffer,
        )
        assertEquals("large", Ps2Graphics.bundles.getValue("speed").audioBuffer)
        assertEquals("standard", Ps2Graphics.bundles.getValue("balanced").audioBuffer)
        assertEquals("standard", Ps2Graphics.bundles.getValue("quality").audioBuffer)
    }
}

/** In-memory SharedPreferences for preset store tests. */
private class FakePrefs : android.content.SharedPreferences {
    private val map = mutableMapOf<String, Any?>()

    override fun getAll(): MutableMap<String, *> = map.toMutableMap()

    override fun getString(
        key: String,
        defValue: String?,
    ): String? = map[key] as? String ?: defValue

    override fun getStringSet(
        key: String,
        defValues: MutableSet<String>?,
    ): MutableSet<String>? = defValues

    override fun getInt(
        key: String,
        defValue: Int,
    ): Int = map[key] as? Int ?: defValue

    override fun getLong(
        key: String,
        defValue: Long,
    ): Long = map[key] as? Long ?: defValue

    override fun getFloat(
        key: String,
        defValue: Float,
    ): Float = map[key] as? Float ?: defValue

    override fun getBoolean(
        key: String,
        defValue: Boolean,
    ): Boolean = map[key] as? Boolean ?: defValue

    override fun contains(key: String): Boolean = key in map

    override fun edit(): android.content.SharedPreferences.Editor = Editor()

    override fun registerOnSharedPreferenceChangeListener(
        listener: android.content.SharedPreferences.OnSharedPreferenceChangeListener?,
    ) = Unit

    override fun unregisterOnSharedPreferenceChangeListener(
        listener: android.content.SharedPreferences.OnSharedPreferenceChangeListener?,
    ) = Unit

    private inner class Editor : android.content.SharedPreferences.Editor {
        override fun putString(
            key: String,
            value: String?,
        ) = apply { map[key] = value }

        override fun putStringSet(
            key: String,
            values: MutableSet<String>?,
        ) = apply { map[key] = values }

        override fun putInt(
            key: String,
            value: Int,
        ) = apply { map[key] = value }

        override fun putLong(
            key: String,
            value: Long,
        ) = apply { map[key] = value }

        override fun putFloat(
            key: String,
            value: Float,
        ) = apply { map[key] = value }

        override fun putBoolean(
            key: String,
            value: Boolean,
        ) = apply { map[key] = value }

        override fun remove(key: String) = apply { map.remove(key) }

        override fun clear() = apply { map.clear() }

        override fun commit(): Boolean = true

        override fun apply() = Unit
    }
}
