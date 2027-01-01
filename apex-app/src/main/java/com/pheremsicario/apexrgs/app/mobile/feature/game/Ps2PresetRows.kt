package com.pheremsicario.apexrgs.app.mobile.feature.game

import android.content.SharedPreferences
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import com.alorma.compose.settings.storage.base.SettingValueState
import com.pheremsicario.apexrgs.app.shared.settings.Ps2Graphics
import com.pheremsicario.apexrgs.app.shared.settings.Ps2PresetStore
import com.pheremsicario.apexrgs.app.utils.android.settings.booleanPreferenceState
import com.pheremsicario.apexrgs.app.utils.android.settings.indexPreferenceState
import com.pheremsicario.apexrgs.lib.preferences.SharedPreferencesHelper
import com.swordfish.libretrodroid.LibretroDroid

/**
 * Hoisted preset-owned row states for one PS2 game, shared by the
 * Display and Performance cards so a preset tap visibly moves every
 * chip in both tabs. Applying a preset batch-writes preferences first,
 * then mirrors the bundle into these states. A manual row tweak
 * re-derives the label: differing from the base preset earns Custom,
 * matching a bundle exactly restores that preset's label.
 */
internal class Ps2PresetRows(
    private val prefs: SharedPreferences,
    private val keys: Ps2Graphics.Keys,
    private val profileState: SettingValueState<Int>,
    val scale: SettingValueState<Int>,
    val adaptiveOutput: SettingValueState<Boolean>,
    val textureFiltering: SettingValueState<Int>,
    val trilinearFiltering: SettingValueState<Int>,
    val blendingAccuracy: SettingValueState<Int>,
    val anisotropicFiltering: SettingValueState<Int>,
    val fxaa: SettingValueState<Boolean>,
    val dithering: SettingValueState<Int>,
    val mipmapping: SettingValueState<Boolean>,
    val eeCycleRate: SettingValueState<Int>,
    val eeCycleSkip: SettingValueState<Int>,
    val mtvu: SettingValueState<Boolean>,
    val instantVu1: SettingValueState<Boolean>,
    val hwDownloadMode: SettingValueState<Int>,
    val frameCap: SettingValueState<Int>,
    val audioBuffer: SettingValueState<Int>,
    initialLabel: String,
    initialBase: String,
) {
    var label by mutableStateOf(initialLabel)
        private set
    var base by mutableStateOf(initialBase)
        private set

    /** True when the stored label needed derivation (legacy rows). */
    val needsLabelSync: Boolean =
        prefs.getString(keys.profile, null) != initialLabel ||
            prefs.getString(keys.presetBase, null) != initialBase

    fun syncLabel() {
        if (needsLabelSync) {
            Ps2PresetStore.persistLabel(prefs, keys, label, base)
            profileState.value = Ps2Graphics.profiles.indexOf(label)
        }
    }

    /** Preset tap: batch-write, then move every chip to the bundle. */
    fun applyPreset(profileKey: String) {
        if (!Ps2PresetStore.apply(prefs, keys, profileKey)) return
        label = profileKey
        base = profileKey
        profileState.value = Ps2Graphics.profiles.indexOf(profileKey)
        val bundle = Ps2Graphics.bundleFor(profileKey) ?: return
        scale.value = Ps2Graphics.scales.indexOf(bundle.scale)
        adaptiveOutput.value = bundle.adaptiveOutput
        textureFiltering.value = Ps2Graphics.textureFilters.indexOf(bundle.textureFiltering)
        trilinearFiltering.value = Ps2Graphics.trilinearFilters.indexOf(bundle.trilinearFiltering)
        blendingAccuracy.value = Ps2Graphics.blendingLevels.indexOf(bundle.blendingAccuracy)
        anisotropicFiltering.value = Ps2Graphics.anisotropicLevels.indexOf(bundle.anisotropicFiltering)
        fxaa.value = bundle.fxaa
        dithering.value = Ps2Graphics.ditherings.indexOf(bundle.dithering)
        mipmapping.value = bundle.mipmapping
        eeCycleRate.value = Ps2Graphics.eeCycleRates.indexOf(bundle.eeCycleRate)
        eeCycleSkip.value = Ps2Graphics.eeCycleSkips.indexOf(bundle.eeCycleSkip)
        mtvu.value = bundle.mtvu
        instantVu1.value = bundle.instantVu1
        hwDownloadMode.value = Ps2Graphics.hwDownloadModes.indexOf(bundle.hwDownloadMode)
        frameCap.value = Ps2Graphics.frameCaps.indexOf(bundle.frameCap)
        audioBuffer.value = Ps2Graphics.audioBuffers.indexOf(bundle.audioBuffer)
        // Frame cap is presentation-only and applies right away.
        LibretroDroid.setFrameCap(Ps2Graphics.frameCapFps(bundle.frameCap))
    }

    /** Call after any owned row changes by hand. */
    fun manualTweak() {
        val values = snapshot()
        val derived = Ps2Graphics.deriveLabel(label, values, values.keys)
        val derivedBase = Ps2Graphics.deriveBase(label, base, derived)
        if (derived != label || derivedBase != base) {
            label = derived
            base = derivedBase
            Ps2PresetStore.persistLabel(prefs, keys, derived, derivedBase)
            profileState.value = Ps2Graphics.profiles.indexOf(derived)
        }
    }

    private fun snapshot(): Map<String, String> =
        mapOf(
            "scale" to Ps2Graphics.scales[scale.value.coerceAtLeast(0)],
            "blendingAccuracy" to Ps2Graphics.blendingLevels[blendingAccuracy.value.coerceAtLeast(0)],
            "anisotropicFiltering" to
                Ps2Graphics.anisotropicLevels[anisotropicFiltering.value.coerceAtLeast(0)],
            "eeCycleRate" to Ps2Graphics.eeCycleRates[eeCycleRate.value.coerceAtLeast(0)],
            "eeCycleSkip" to Ps2Graphics.eeCycleSkips[eeCycleSkip.value.coerceAtLeast(0)],
            "hwDownloadMode" to Ps2Graphics.hwDownloadModes[hwDownloadMode.value.coerceAtLeast(0)],
            "frameCap" to Ps2Graphics.frameCaps[frameCap.value.coerceAtLeast(0)],
            "textureFiltering" to Ps2Graphics.textureFilters[textureFiltering.value.coerceAtLeast(0)],
            "trilinearFiltering" to
                Ps2Graphics.trilinearFilters[trilinearFiltering.value.coerceAtLeast(0)],
            "fxaa" to fxaa.value.toString(),
            "dithering" to Ps2Graphics.ditherings[dithering.value.coerceAtLeast(0)],
            "mipmapping" to mipmapping.value.toString(),
            "adaptiveOutput" to adaptiveOutput.value.toString(),
            "audioBuffer" to Ps2Graphics.audioBuffers[audioBuffer.value.coerceAtLeast(0)],
            "mtvu" to mtvu.value.toString(),
            "instantVu1" to instantVu1.value.toString(),
        )
}

@Composable
internal fun rememberPs2PresetRows(
    keys: Ps2Graphics.Keys,
    profileState: SettingValueState<Int>,
): Ps2PresetRows {
    val prefs = SharedPreferencesHelper.getSharedPreferences(LocalContext.current)
    val scale = indexPreferenceState(keys.scale, "auto", Ps2Graphics.scales)
    val adaptiveOutput = booleanPreferenceState(keys.adaptiveOutput, true)
    val textureFiltering =
        indexPreferenceState(keys.textureFiltering, "Bilinear (PS2)", Ps2Graphics.textureFilters)
    val trilinearFiltering =
        indexPreferenceState(keys.trilinearFiltering, "Automatic", Ps2Graphics.trilinearFilters)
    val blendingAccuracy = indexPreferenceState(keys.blendingAccuracy, "Basic", Ps2Graphics.blendingLevels)
    val anisotropicFiltering =
        indexPreferenceState(keys.anisotropicFiltering, "auto", Ps2Graphics.anisotropicLevels)
    val fxaa = booleanPreferenceState(keys.fxaa, false)
    val dithering = indexPreferenceState(keys.dithering, "Unscaled", Ps2Graphics.ditherings)
    val mipmapping = booleanPreferenceState(keys.mipmapping, true)
    val eeCycleRate = indexPreferenceState(keys.eeCycleRate, "100% (default)", Ps2Graphics.eeCycleRates)
    val eeCycleSkip = indexPreferenceState(keys.eeCycleSkip, "disabled", Ps2Graphics.eeCycleSkips)
    val mtvu = booleanPreferenceState(keys.mtvu, true)
    val instantVu1 = booleanPreferenceState(keys.instantVu1, true)
    val hwDownloadMode =
        indexPreferenceState(keys.hwDownloadMode, "Accurate", Ps2Graphics.hwDownloadModes)
    val frameCap = indexPreferenceState(keys.frameCap, "native", Ps2Graphics.frameCaps)
    val audioBuffer = indexPreferenceState(keys.audioBuffer, "standard", Ps2Graphics.audioBuffers)
    val rows =
        remember(keys.profile) {
            val storedProfile = prefs.getString(keys.profile, null)
            val storedBase = prefs.getString(keys.presetBase, null)
            val (values, present) = Ps2PresetStore.snapshot(prefs, keys)
            val label = Ps2Graphics.deriveLabel(storedProfile, values, present)
            val base = Ps2Graphics.deriveBase(storedProfile, storedBase, label)
            Ps2PresetRows(
                prefs = prefs,
                keys = keys,
                profileState = profileState,
                scale = scale,
                adaptiveOutput = adaptiveOutput,
                textureFiltering = textureFiltering,
                trilinearFiltering = trilinearFiltering,
                blendingAccuracy = blendingAccuracy,
                anisotropicFiltering = anisotropicFiltering,
                fxaa = fxaa,
                dithering = dithering,
                mipmapping = mipmapping,
                eeCycleRate = eeCycleRate,
                eeCycleSkip = eeCycleSkip,
                mtvu = mtvu,
                instantVu1 = instantVu1,
                hwDownloadMode = hwDownloadMode,
                frameCap = frameCap,
                audioBuffer = audioBuffer,
                initialLabel = label,
                initialBase = base,
            )
        }
    // Persist a derived label (legacy hand-tuned rows) once, without
    // touching any owned row value.
    LaunchedEffect(rows) { rows.syncLabel() }
    return rows
}
