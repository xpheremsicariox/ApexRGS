package com.pheremsicario.apexrgs.app.mobile.feature.game

import android.content.SharedPreferences
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.alorma.compose.settings.storage.base.SettingValueState
import com.pheremsicario.apexrgs.R
import com.pheremsicario.apexrgs.app.shared.settings.AutoTuningStore
import com.pheremsicario.apexrgs.app.shared.settings.Ps2Graphics
import com.pheremsicario.apexrgs.app.shared.settings.Ps2PresetStore
import com.pheremsicario.apexrgs.app.shared.settings.TuningSetting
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
    val autoTuning: SettingValueState<Boolean>,
    // Deliberate rows a preset tap never touches.
    val renderer: SettingValueState<Int>,
    val swThreads: SettingValueState<Int>,
    val aspectRatio: SettingValueState<Int>,
    val deinterlacing: SettingValueState<Int>,
    val showFps: SettingValueState<Boolean>,
    val fastBoot: SettingValueState<Boolean>,
    initialLabel: String,
    initialBase: String,
) {
    var label by mutableStateOf(initialLabel)
        private set
    var base by mutableStateOf(initialBase)
        private set

    /** True when this game has its own Clock Speed row saved. */
    var clockOwnRow by mutableStateOf(prefs.contains(keys.eeCycleRate))
        private set

    /** Global PS2 Clock Speed default this game falls back to. */
    val globalClock: String
        get() =
            prefs
                .getString(Ps2Graphics.GLOBAL_CLOCK_KEY, null)
                ?.takeIf { it in Ps2Graphics.eeCycleRates }
                ?: Ps2Graphics.CLOCK_DEFAULT

    /**
     * Clear this game's Clock Speed row so the global default
     * applies again. The chip moves to the global value; the preset
     * label re-derives like any manual tweak.
     */
    fun clearClockToGlobal() {
        prefs.edit().remove(keys.eeCycleRate).commit()
        clockOwnRow = false
        eeCycleRate.value = Ps2Graphics.eeCycleRates.indexOf(globalClock)
        manualTweak()
    }

    /** Call after the Clock Speed chip changes by hand. */
    fun clockTweaked() {
        clockOwnRow = true
        manualTweak()
    }

    /** Plain tuning status under the toggle; refreshed from prefs. */
    var autoTuningStatus by mutableStateOf(AutoTuningStore.loadState(prefs, keys).statusText())
        private set

    fun refreshAutoTuningStatus() {
        autoTuningStatus = AutoTuningStore.loadState(prefs, keys).statusText()
    }

    /**
     * Opt in/out of Automatic Performance Tuning for this game.
     * Turning it off undoes a pending trial's written value (and
     * restores a live frame cap) instead of stranding the change.
     */
    fun setAutoTuning(enabled: Boolean) {
        val reverted = AutoTuningStore.setEnabled(prefs, keys, enabled)
        autoTuning.value = enabled
        if (reverted != null) {
            // Mirror the restored row into the chips the player sees.
            when (reverted.setting) {
                TuningSetting.FRAME_CAP -> {
                    frameCap.value = Ps2Graphics.frameCaps.indexOf(reverted.from)
                    LibretroDroid.setFrameCap(Ps2Graphics.frameCapFps(reverted.from))
                }
                TuningSetting.ADAPTIVE_OUTPUT -> adaptiveOutput.value = reverted.from == "true"
                TuningSetting.SCALE -> scale.value = Ps2Graphics.scales.indexOf(reverted.from)
                TuningSetting.ANISOTROPIC ->
                    anisotropicFiltering.value =
                        Ps2Graphics.anisotropicLevels.indexOf(reverted.from)
                TuningSetting.BLENDING ->
                    blendingAccuracy.value = Ps2Graphics.blendingLevels.indexOf(reverted.from)
                TuningSetting.EE_CYCLE_RATE -> eeCycleRate.value = Ps2Graphics.eeCycleRates.indexOf(reverted.from)
            }
        }
        refreshAutoTuningStatus()
    }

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
        // The player's preset wins over any tuning trial in flight.
        AutoTuningStore.cancelTrial(prefs, keys)
        refreshAutoTuningStatus()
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
        clockOwnRow = true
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
        // A hand change invalidates a tuning trial's measurement;
        // the player's values stay exactly as they set them.
        AutoTuningStore.cancelTrial(prefs, keys)
        refreshAutoTuningStatus()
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
    // No per-game Clock Speed row: the chip shows the global PS2
    // default, which is exactly what the next launch will use.
    val globalClock =
        prefs
            .getString(Ps2Graphics.GLOBAL_CLOCK_KEY, null)
            ?.takeIf { it in Ps2Graphics.eeCycleRates }
            ?: Ps2Graphics.CLOCK_DEFAULT
    val eeCycleRate = indexPreferenceState(keys.eeCycleRate, globalClock, Ps2Graphics.eeCycleRates)
    val eeCycleSkip = indexPreferenceState(keys.eeCycleSkip, "disabled", Ps2Graphics.eeCycleSkips)
    val mtvu = booleanPreferenceState(keys.mtvu, true)
    val instantVu1 = booleanPreferenceState(keys.instantVu1, true)
    val hwDownloadMode =
        indexPreferenceState(keys.hwDownloadMode, "Accurate", Ps2Graphics.hwDownloadModes)
    val frameCap = indexPreferenceState(keys.frameCap, "native", Ps2Graphics.frameCaps)
    val audioBuffer = indexPreferenceState(keys.audioBuffer, "standard", Ps2Graphics.audioBuffers)
    val autoTuning = booleanPreferenceState(keys.autoTuning, false)
    val renderer =
        indexPreferenceState(keys.renderer, Ps2Graphics.RENDERER_AUTO, Ps2Graphics.rendererChoices)
    val swThreads = indexPreferenceState(keys.swThreads, "2", Ps2Graphics.swThreadCounts)
    val aspectRatio =
        indexPreferenceState(keys.aspectRatio, Ps2Graphics.aspectRatios.first(), Ps2Graphics.aspectRatios)
    val deinterlacing =
        indexPreferenceState(keys.deinterlacing, Ps2Graphics.deinterlacings.first(), Ps2Graphics.deinterlacings)
    val showFps = booleanPreferenceState(keys.showFps, false)
    val fastBoot = booleanPreferenceState(keys.fastBoot, true)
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
                autoTuning = autoTuning,
                renderer = renderer,
                swThreads = swThreads,
                aspectRatio = aspectRatio,
                deinterlacing = deinterlacing,
                showFps = showFps,
                fastBoot = fastBoot,
                initialLabel = label,
                initialBase = base,
            )
        }
    // Persist a derived label (legacy hand-tuned rows) once, without
    // touching any owned row value.
    LaunchedEffect(rows) { rows.syncLabel() }
    return rows
}

/**
 * Automatic Performance Tuning toggle for the Performance card.
 * Functional row only; the card restyle places it. Status text
 * refreshes live while the card is open, so a step kept or reverted
 * during play shows without reopening the menu.
 */
@Composable
internal fun AutomaticTuningRow(rows: Ps2PresetRows) {
    val context = LocalContext.current
    DisposableEffect(rows, context) {
        val prefs = SharedPreferencesHelper.getSharedPreferences(context)
        val listener =
            SharedPreferences.OnSharedPreferenceChangeListener { _, _ ->
                rows.refreshAutoTuningStatus()
            }
        prefs.registerOnSharedPreferenceChangeListener(listener)
        rows.refreshAutoTuningStatus()
        onDispose { prefs.unregisterOnSharedPreferenceChangeListener(listener) }
    }
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    stringResource(R.string.ps2_auto_tuning_title),
                    color = Color.White,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Medium,
                )
                Text(
                    stringResource(R.string.ps2_auto_tuning_hint),
                    color = Color.White.copy(alpha = 0.7f),
                    fontSize = 12.sp,
                )
            }
            Switch(
                checked = rows.autoTuning.value,
                onCheckedChange = { rows.setAutoTuning(it) },
            )
        }
        if (rows.autoTuning.value) {
            Text(
                rows.autoTuningStatus,
                color = Color.White.copy(alpha = 0.85f),
                fontSize = 12.sp,
                modifier = Modifier.padding(top = 2.dp),
            )
        }
    }
}
