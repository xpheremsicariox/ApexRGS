package com.pheremsicario.apexrgs.app.shared.settings

import android.content.SharedPreferences
import com.pheremsicario.apexrgs.lib.controller.ControllerTypePrefs
import com.pheremsicario.apexrgs.lib.core.CoreVariable
import com.pheremsicario.apexrgs.lib.library.SystemID

/**
 * ARMSX2 choices are resolved once, before the game creates its graphics
 * context. Every field is a per-game launch snapshot: menu changes apply
 * on the next game start, never live. Null means the core default, which
 * matches the behavior before these options were exposed.
 *
 * Presets materialize: tapping Battery/Speed/Balanced/Quality batch-writes
 * every preset-owned row below, so the chips the player sees are the exact
 * values the next launch uses. Launch never re-derives owned values from
 * the profile; the only launch-time forcing left is the battery/thermal
 * safety overlay, which caps scale/anisotropic for that session without
 * rewriting the saved rows.
 */
data class Ps2Graphics(
    val scale: String?,
    val adaptiveOutput: Boolean = true,
    val aspectRatio: String? = null,
    val deinterlacing: String? = null,
    val textureFiltering: String? = null,
    val trilinearFiltering: String? = null,
    val blendingAccuracy: String? = null,
    val anisotropicFiltering: String? = null,
    val fxaa: Boolean = false,
    val dithering: String? = null,
    val mipmapping: Boolean = true,
    val eeCycleRate: String? = null,
    val eeCycleSkip: String? = null,
    val mtvu: Boolean = true,
    val instantVu1: Boolean = true,
    val hwDownloadMode: String? = null,
    val frameCap: String? = null,
    val audioBuffer: String? = null,
) {
    class Keys(
        gameKey: String,
    ) {
        private val id = ControllerTypePrefs.hashKey(gameKey)
        val profile = PerformanceProfile.gamePreferenceKey(SystemID.PS2_DISC, id)
        val presetBase = "ps2_preset_base_$id"
        val scale = "ps2_scale_$id"
        val adaptiveOutput = "ps2_adaptive_output_$id"
        val aspectRatio = "ps2_aspect_ratio_$id"
        val deinterlacing = "ps2_deinterlacing_$id"
        val textureFiltering = "ps2_texture_filtering_$id"
        val trilinearFiltering = "ps2_trilinear_filtering_$id"
        val blendingAccuracy = "ps2_blending_accuracy_$id"
        val anisotropicFiltering = "ps2_anisotropic_filtering_$id"
        val fxaa = "ps2_fxaa_$id"
        val dithering = "ps2_dithering_$id"
        val mipmapping = "ps2_mipmapping_$id"
        val eeCycleRate = "ps2_ee_cycle_rate_$id"
        val eeCycleSkip = "ps2_ee_cycle_skip_$id"
        val mtvu = "ps2_mtvu_$id"
        val instantVu1 = "ps2_instant_vu1_$id"
        val hwDownloadMode = "ps2_hw_download_mode_$id"
        val frameCap = "ps2_frame_cap_$id"
        val audioBuffer = "ps2_audio_buffer_$id"

        // Automatic Performance Tuning opt-in + persisted trial state.
        // Not preset-owned: a preset tap never toggles it, it only
        // cancels a pending trial (see AutoTuningStore.cancelTrial).
        val autoTuning = "ps2_auto_tuning_$id"
        val autoTuningState = "ps2_auto_tuning_state_$id"

        /** Every preference key a preset owns, for presence checks. */
        fun ownedKeys(): List<String> =
            listOf(
                scale,
                adaptiveOutput,
                textureFiltering,
                trilinearFiltering,
                blendingAccuracy,
                anisotropicFiltering,
                fxaa,
                dithering,
                mipmapping,
                eeCycleRate,
                eeCycleSkip,
                mtvu,
                instantVu1,
                hwDownloadMode,
                frameCap,
                audioBuffer,
            )
    }

    /**
     * Launch variables from the materialized rows exactly as saved.
     * [safetyOverlay] is the battery-saver/thermal session cap: 1x and
     * anisotropic off for this launch only, saved rows untouched.
     * Aspect ratio and deinterlacing are never preset-owned.
     */
    fun variables(safetyOverlay: Boolean): List<CoreVariable> {
        val multiplier =
            when {
                safetyOverlay -> "1x"
                scale != null && scale != "auto" && scale in scales -> scale
                else -> "1x"
            }
        return buildList {
            // OpenGL is the only PS2 renderer. Saved renderer and
            // software-worker choices from older builds are never
            // read again, so they cannot reach the core.
            add(CoreVariable(RENDERER, OPENGL))
            add(CoreVariable("armsx2_upscale", multiplier))
            add(CoreVariable("armsx2_aspect_ratio", aspectRatio.validOr(aspectRatios, aspectRatios.first())))
            add(
                CoreVariable(
                    "armsx2_deinterlacing",
                    deinterlacing.validOr(deinterlacings, deinterlacings.first()),
                ),
            )
            // The core expects disabled/2x/4x/8x/16x; the old
            // "2"/"0" values were silently ignored. "auto" is the
            // pre-preset saved value and launches as off; presets
            // write a concrete level instead.
            val anisotropic =
                when {
                    safetyOverlay -> "disabled"
                    anisotropicFiltering != null &&
                        anisotropicFiltering != "auto" &&
                        anisotropicFiltering in anisotropicLevels ->
                        anisotropicFiltering
                    else -> "disabled"
                }
            add(CoreVariable("armsx2_anisotropic_filtering", anisotropic))
            add(CoreVariable("armsx2_fxaa", if (fxaa) "enabled" else "disabled"))
            add(
                CoreVariable(
                    "armsx2_blending_accuracy",
                    blendingAccuracy.validOr(blendingLevels, "Basic"),
                ),
            )
            add(
                CoreVariable(
                    "armsx2_texture_filtering",
                    textureFiltering.validOr(textureFilters, "Bilinear (PS2)"),
                ),
            )
            add(
                CoreVariable(
                    "armsx2_trilinear_filtering",
                    trilinearFiltering.validOr(trilinearFilters, trilinearFilters.first()),
                ),
            )
            add(CoreVariable("armsx2_dithering", dithering.validOr(ditherings, ditherings.first())))
            add(CoreVariable("armsx2_mipmapping", if (mipmapping) "enabled" else "disabled"))
            // Unsynchronized readbacks race the GS thread on Mali
            // drivers (SIGSEGV in libGLES_mali at launch); gate it to
            // Disable Readbacks at launch whatever row was saved.
            val hwDownload =
                hwDownloadMode
                    .validOr(hwDownloadModes, hwDownloadModes.first())
                    .let { if (it == "Unsynchronized") "Disable Readbacks" else it }
            add(CoreVariable("armsx2_hw_download_mode", hwDownload))
            add(CoreVariable("armsx2_ee_cycle_rate", eeCycleRate.validOr(eeCycleRates, "100% (default)")))
            add(CoreVariable("armsx2_ee_cycle_skip", eeCycleSkip.validOr(eeCycleSkips, eeCycleSkips.first())))
            add(CoreVariable("armsx2_mtvu", if (mtvu) "enabled" else "disabled"))
            add(CoreVariable("armsx2_instant_vu1", if (instantVu1) "enabled" else "disabled"))
        }
    }

    private fun String?.validOr(
        options: List<String>,
        fallback: String,
    ): String = takeIf { it != null && it in options } ?: fallback

    companion object {
        const val RENDERER = "armsx2_renderer"
        const val OPENGL = "OpenGL"
        const val BATTERY = "battery"
        const val CUSTOM = "custom"
        const val INHERIT = "inherit"

        /** Selectable preset chips, Custom last (derived, never tapped into existence). */
        val profiles = listOf(INHERIT, BATTERY, "speed", "balanced", "quality", CUSTOM)

        /** Presets with a materialized bundle. Auto/Custom have none. */
        val presetKeys = listOf(BATTERY, "speed", "balanced", "quality")
        val scales = listOf("auto", "1x", "2x", "3x", "4x")

        // Exact core option values (docs.libretro.com/library/armsx2).
        val aspectRatios = listOf("Auto (4:3 / 3:2 progressive)", "4:3", "16:9", "Stretch")
        val deinterlacings =
            listOf(
                "Automatic",
                "Off",
                "Weave TFF",
                "Weave BFF",
                "Bob TFF",
                "Bob BFF",
                "Blend TFF",
                "Blend BFF",
                "Adaptive TFF",
                "Adaptive BFF",
            )
        val textureFilters =
            listOf("Nearest", "Bilinear (Forced)", "Bilinear (PS2)", "Bilinear (Forced excluding sprites)")
        val trilinearFilters = listOf("Automatic", "Off", "Trilinear (PS2)", "Trilinear (Forced)")
        val blendingLevels = listOf("Minimum", "Basic", "Medium", "High")
        val anisotropicLevels = listOf("auto", "disabled", "2x", "4x")
        val ditherings = listOf("Unscaled", "Off", "Scaled")
        val eeCycleRates = listOf("50%", "60%", "75%", "100% (default)", "130%", "180%", "300%")
        val eeCycleSkips = listOf("disabled", "mild", "moderate", "maximum")
        val hwDownloadModes = listOf("Accurate", "Disable Readbacks", "Unsynchronized", "Disabled")

        // Presentation cap only: emulation and audio keep full speed.
        val frameCaps = listOf("native", "30", "60")

        // Per-game audio buffer choice. There is no native reserve
        // size setter behind this: large/low map onto the existing
        // low-latency audio switch, standard follows the global one.
        val audioBuffers = listOf("large", "standard", "low")

        fun frameCapFps(value: String?): Int = value?.toIntOrNull()?.takeIf { it == 30 || it == 60 } ?: 0

        /** large = stable buffer (low-latency off), low = low-latency on, standard = global setting. */
        fun audioLowLatency(
            buffer: String?,
            globalLowLatency: Boolean,
        ): Boolean =
            when (buffer) {
                "large" -> false
                "low" -> true
                else -> globalLowLatency
            }

        /**
         * The preset table. Renderer, aspect ratio, widescreen and
         * deinterlacing patches are deliberately not preset-owned.
         * MTVU and Instant VU1 stay on in every preset.
         */
        val bundles: Map<String, Ps2PresetBundle> =
            mapOf(
                BATTERY to
                    Ps2PresetBundle(
                        scale = "1x",
                        blendingAccuracy = "Basic",
                        anisotropicFiltering = "disabled",
                        eeCycleRate = "100% (default)",
                        eeCycleSkip = "disabled",
                        hwDownloadMode = "Accurate",
                        frameCap = "30",
                        textureFiltering = "Bilinear (PS2)",
                        trilinearFiltering = "Automatic",
                        fxaa = false,
                        dithering = "Unscaled",
                        mipmapping = true,
                        adaptiveOutput = false,
                        audioBuffer = "large",
                    ),
                "speed" to
                    Ps2PresetBundle(
                        scale = "1x",
                        blendingAccuracy = "Basic",
                        anisotropicFiltering = "disabled",
                        eeCycleRate = "100% (default)",
                        eeCycleSkip = "disabled",
                        hwDownloadMode = "Accurate",
                        frameCap = "30",
                        textureFiltering = "Bilinear (PS2)",
                        trilinearFiltering = "Automatic",
                        fxaa = false,
                        dithering = "Unscaled",
                        mipmapping = true,
                        adaptiveOutput = true,
                        audioBuffer = "large",
                    ),
                "balanced" to
                    Ps2PresetBundle(
                        scale = "1x",
                        blendingAccuracy = "Basic",
                        anisotropicFiltering = "2x",
                        eeCycleRate = "100% (default)",
                        eeCycleSkip = "disabled",
                        hwDownloadMode = "Accurate",
                        frameCap = "native",
                        textureFiltering = "Bilinear (PS2)",
                        trilinearFiltering = "Automatic",
                        fxaa = false,
                        dithering = "Unscaled",
                        mipmapping = true,
                        adaptiveOutput = true,
                        audioBuffer = "standard",
                    ),
                "quality" to
                    Ps2PresetBundle(
                        scale = "2x",
                        blendingAccuracy = "Medium",
                        anisotropicFiltering = "4x",
                        eeCycleRate = "100% (default)",
                        eeCycleSkip = "disabled",
                        hwDownloadMode = "Accurate",
                        frameCap = "native",
                        textureFiltering = "Bilinear (PS2)",
                        trilinearFiltering = "Automatic",
                        fxaa = true,
                        dithering = "Unscaled",
                        mipmapping = true,
                        adaptiveOutput = false,
                        audioBuffer = "low",
                    ),
            )

        fun bundleFor(profileKey: String?): Ps2PresetBundle? = bundles[profileKey]

        /**
         * Which chip label the current rows earn. [values] is the full
         * owned-row snapshot (defaults filled in); [present] names the
         * rows actually saved for this game. A full snapshot matching a
         * bundle restores that preset's label. Otherwise, saved rows
         * differing from the stored preset's bundle derive Custom —
         * absent rows never do, so upgrading never relabels or
         * overwrites a game whose rows were never touched.
         */
        fun deriveLabel(
            storedProfile: String?,
            values: Map<String, String>,
            present: Set<String>,
        ): String {
            for ((key, bundle) in bundles) {
                if (present.containsAll(bundle.fieldMap().keys) && values == bundle.fieldMap()) {
                    return key
                }
            }
            return when {
                storedProfile in presetKeys -> {
                    val bundle = bundles.getValue(storedProfile!!).fieldMap()
                    if (present.any { values[it] != bundle[it] }) CUSTOM else storedProfile
                }
                storedProfile == CUSTOM -> CUSTOM
                // Auto with saved owned rows is a hand-tuned setup,
                // not Auto; its base stays inherit for surface caps.
                present.isNotEmpty() -> CUSTOM
                else -> INHERIT
            }
        }

        /**
         * Base preset kept for surface-cap derivation when the label is
         * Custom: the preset the player started from, or inherit when
         * they tuned from Auto.
         */
        fun deriveBase(
            storedProfile: String?,
            storedBase: String?,
            derivedLabel: String,
        ): String =
            when {
                derivedLabel in presetKeys -> derivedLabel
                derivedLabel == CUSTOM ->
                    when {
                        storedBase in presetKeys || storedBase == INHERIT -> storedBase!!
                        storedProfile in presetKeys || storedProfile == INHERIT -> storedProfile!!
                        else -> INHERIT
                    }
                else -> INHERIT
            }

        /** The profile that drives surface caps for a stored label/base pair. */
        fun surfaceProfileKey(
            storedProfile: String?,
            storedBase: String?,
        ): String? = if (storedProfile == CUSTOM) storedBase ?: INHERIT else storedProfile

        /**
         * Pre-preset games saved scale/anisotropic as "auto" and the
         * old launch code resolved them from the profile (Quality 2x,
         * everything else native/off). Keep that exact outcome in
         * memory — never written back — until the player taps a
         * preset or a row, which materializes concrete values.
         */
        fun legacyScale(
            storedProfile: String?,
            savedScale: String?,
        ): String? =
            if (savedScale == null || savedScale == "auto") {
                if (storedProfile == "quality") "2x" else "1x"
            } else {
                savedScale
            }

        fun legacyAnisotropic(
            storedProfile: String?,
            savedAnisotropic: String?,
        ): String? =
            if (savedAnisotropic == null || savedAnisotropic == "auto") {
                if (storedProfile == "quality") "2x" else "disabled"
            } else {
                savedAnisotropic
            }
    }
}

/** Every row a PS2 preset owns, as concrete saved values. */
data class Ps2PresetBundle(
    val scale: String,
    val blendingAccuracy: String,
    val anisotropicFiltering: String,
    val eeCycleRate: String,
    val eeCycleSkip: String,
    val hwDownloadMode: String,
    val frameCap: String,
    val textureFiltering: String,
    val trilinearFiltering: String,
    val fxaa: Boolean,
    val dithering: String,
    val mipmapping: Boolean,
    val adaptiveOutput: Boolean,
    val audioBuffer: String,
    val mtvu: Boolean = true,
    val instantVu1: Boolean = true,
) {
    /** Field name to saved-value spelling, for label derivation. */
    fun fieldMap(): Map<String, String> =
        mapOf(
            "scale" to scale,
            "blendingAccuracy" to blendingAccuracy,
            "anisotropicFiltering" to anisotropicFiltering,
            "eeCycleRate" to eeCycleRate,
            "eeCycleSkip" to eeCycleSkip,
            "hwDownloadMode" to hwDownloadMode,
            "frameCap" to frameCap,
            "textureFiltering" to textureFiltering,
            "trilinearFiltering" to trilinearFiltering,
            "fxaa" to fxaa.toString(),
            "dithering" to dithering,
            "mipmapping" to mipmapping.toString(),
            "adaptiveOutput" to adaptiveOutput.toString(),
            "audioBuffer" to audioBuffer,
            "mtvu" to mtvu.toString(),
            "instantVu1" to instantVu1.toString(),
        )
}

/**
 * Reads/writes the materialized preset rows in preferences. Applying a
 * preset is one editor batch: profile, base and every owned row land
 * together, so a launch can never see half a preset.
 */
object Ps2PresetStore {
    /** Owned-row snapshot with UI defaults filled in, plus which rows are actually saved. */
    fun snapshot(
        prefs: SharedPreferences,
        keys: Ps2Graphics.Keys,
    ): Pair<Map<String, String>, Set<String>> {
        val present = mutableSetOf<String>()

        fun string(
            field: String,
            key: String,
            default: String,
        ): String {
            if (prefs.contains(key)) present += field
            return prefs.getString(key, default) ?: default
        }

        fun boolean(
            field: String,
            key: String,
            default: Boolean,
        ): String {
            if (prefs.contains(key)) present += field
            return prefs.getBoolean(key, default).toString()
        }
        val values =
            mapOf(
                "scale" to string("scale", keys.scale, "auto"),
                "blendingAccuracy" to string("blendingAccuracy", keys.blendingAccuracy, "Basic"),
                "anisotropicFiltering" to string("anisotropicFiltering", keys.anisotropicFiltering, "auto"),
                "eeCycleRate" to string("eeCycleRate", keys.eeCycleRate, "100% (default)"),
                "eeCycleSkip" to string("eeCycleSkip", keys.eeCycleSkip, "disabled"),
                "hwDownloadMode" to string("hwDownloadMode", keys.hwDownloadMode, "Accurate"),
                "frameCap" to string("frameCap", keys.frameCap, "native"),
                "textureFiltering" to string("textureFiltering", keys.textureFiltering, "Bilinear (PS2)"),
                "trilinearFiltering" to
                    string("trilinearFiltering", keys.trilinearFiltering, "Automatic"),
                "fxaa" to boolean("fxaa", keys.fxaa, false),
                "dithering" to string("dithering", keys.dithering, "Unscaled"),
                "mipmapping" to boolean("mipmapping", keys.mipmapping, true),
                "adaptiveOutput" to boolean("adaptiveOutput", keys.adaptiveOutput, true),
                "audioBuffer" to string("audioBuffer", keys.audioBuffer, "standard"),
                "mtvu" to boolean("mtvu", keys.mtvu, true),
                "instantVu1" to boolean("instantVu1", keys.instantVu1, true),
            )
        return values to present
    }

    /**
     * Batch-write [profileKey] and its bundle. Auto writes only the
     * label/base and leaves the saved rows exactly as they are.
     * Returns false for Custom/unknown, which are never applied.
     */
    fun apply(
        prefs: SharedPreferences,
        keys: Ps2Graphics.Keys,
        profileKey: String,
    ): Boolean {
        val editor = prefs.edit()
        when {
            profileKey == Ps2Graphics.INHERIT -> {
                editor.putString(keys.profile, Ps2Graphics.INHERIT)
                editor.putString(keys.presetBase, Ps2Graphics.INHERIT)
            }
            profileKey in Ps2Graphics.presetKeys -> {
                val bundle = Ps2Graphics.bundles.getValue(profileKey)
                editor.putString(keys.profile, profileKey)
                editor.putString(keys.presetBase, profileKey)
                editor.putString(keys.scale, bundle.scale)
                editor.putString(keys.blendingAccuracy, bundle.blendingAccuracy)
                editor.putString(keys.anisotropicFiltering, bundle.anisotropicFiltering)
                editor.putString(keys.eeCycleRate, bundle.eeCycleRate)
                editor.putString(keys.eeCycleSkip, bundle.eeCycleSkip)
                editor.putString(keys.hwDownloadMode, bundle.hwDownloadMode)
                editor.putString(keys.frameCap, bundle.frameCap)
                editor.putString(keys.textureFiltering, bundle.textureFiltering)
                editor.putString(keys.trilinearFiltering, bundle.trilinearFiltering)
                editor.putBoolean(keys.fxaa, bundle.fxaa)
                editor.putString(keys.dithering, bundle.dithering)
                editor.putBoolean(keys.mipmapping, bundle.mipmapping)
                editor.putBoolean(keys.adaptiveOutput, bundle.adaptiveOutput)
                editor.putString(keys.audioBuffer, bundle.audioBuffer)
                editor.putBoolean(keys.mtvu, bundle.mtvu)
                editor.putBoolean(keys.instantVu1, bundle.instantVu1)
            }
            else -> return false
        }
        // Commit, not apply: the launch snapshot reads these rows
        // immediately after a preset tap on the optimizing screen,
        // and the rows on disk must be the rows that launch.
        editor.commit()
        return true
    }

    /**
     * One-way row migration for games saved under the old Speed/
     * Battery bundles: trilinear Off and dithering Off only bought
     * core unsafe-settings warnings, and Unsynchronized hardware
     * download crashed the GS thread on Mali. Rewrite just those
     * rows to the current bundle values, and only when every other
     * saved row still matches that bundle — a hand-tuned Custom
     * setup is never touched. Returns true when rows changed.
     */
    fun migrateLegacyPresetRows(
        prefs: SharedPreferences,
        keys: Ps2Graphics.Keys,
    ): Boolean {
        val profile = prefs.getString(keys.profile, null) ?: return false
        if (profile != "speed" && profile != Ps2Graphics.BATTERY) return false
        val bundle = Ps2Graphics.bundles.getValue(profile).fieldMap()
        val (values, present) = snapshot(prefs, keys)
        // Old Speed/Battery bundles also wrote EE 75%/mild skip,
        // Minimum blending and Disable Readbacks. Those bought
        // warning boxes and crash risk on Mali for little gain;
        // the current bundles keep proven-safe defaults and get
        // their speed from the frame cap and adaptive output.
        val legacy =
            mapOf(
                "trilinearFiltering" to "Off",
                "dithering" to "Off",
                "hwDownloadMode" to "Unsynchronized",
                "eeCycleRate" to "75%",
                "eeCycleSkip" to "mild",
                "blendingAccuracy" to "Minimum",
            )
        val matchesOldBundle =
            present.all { field ->
                values[field] == bundle[field] ||
                    values[field] == legacy[field] ||
                    (field == "hwDownloadMode" && values[field] == "Disable Readbacks")
            }
        if (!matchesOldBundle) return false
        val editor = prefs.edit()
        var changed = false
        if (values["trilinearFiltering"] == "Off") {
            editor.putString(keys.trilinearFiltering, bundle.getValue("trilinearFiltering"))
            changed = true
        }
        if (values["dithering"] == "Off") {
            editor.putString(keys.dithering, bundle.getValue("dithering"))
            changed = true
        }
        if (values["hwDownloadMode"] == "Unsynchronized") {
            editor.putString(keys.hwDownloadMode, bundle.getValue("hwDownloadMode"))
            changed = true
        }
        if (values["hwDownloadMode"] == "Disable Readbacks") {
            editor.putString(keys.hwDownloadMode, bundle.getValue("hwDownloadMode"))
            changed = true
        }
        if (values["eeCycleRate"] == "75%") {
            editor.putString(keys.eeCycleRate, bundle.getValue("eeCycleRate"))
            changed = true
        }
        if (values["eeCycleSkip"] == "mild") {
            editor.putString(keys.eeCycleSkip, bundle.getValue("eeCycleSkip"))
            changed = true
        }
        if (values["blendingAccuracy"] == "Minimum") {
            editor.putString(keys.blendingAccuracy, bundle.getValue("blendingAccuracy"))
            changed = true
        }
        if (changed) editor.commit()
        return changed
    }

    /** Persist a derived Custom/preset label plus its surface base. */
    fun persistLabel(
        prefs: SharedPreferences,
        keys: Ps2Graphics.Keys,
        label: String,
        base: String,
    ) {
        prefs
            .edit()
            .putString(keys.profile, label)
            .putString(keys.presetBase, base)
            .apply()
    }
}
