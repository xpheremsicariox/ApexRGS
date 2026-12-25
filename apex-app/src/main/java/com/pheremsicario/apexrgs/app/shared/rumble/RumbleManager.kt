package com.pheremsicario.apexrgs.app.shared.rumble

import android.content.Context
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.view.InputDevice
import com.pheremsicario.apexrgs.app.mobile.feature.settings.SettingsManager
import com.pheremsicario.apexrgs.app.shared.input.InputDeviceManager
import com.swordfish.libretrodroid.RumbleEvent
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.withContext

class RumbleManager(
    private val applicationContext: Context,
    private val settingsManager: SettingsManager,
    private val inputDeviceManager: InputDeviceManager,
) {
    suspend fun collectAndProcessRumbleEvents(events: Flow<RumbleEvent>) =
        withContext(Dispatchers.IO) {
            inputDeviceManager.getEnabledInputsObservable().collectLatest { pads ->
                val outputs = getOutputs(pads)
                if (outputs.none { it != null }) return@collectLatest
                try {
                    events.collect { event ->
                        outputs.getOrNull(event.port)?.applyEvent(event)
                    }
                } finally {
                    outputs.forEach { it?.stop() }
                }
            }
        }

    private suspend fun getOutputs(pads: List<InputDevice>): List<RumbleOutput?> {
        if (pads.isNotEmpty()) {
            // Keep empty slots so a controller without a motor cannot shift another player's port.
            return pads.map { pad -> outputFor(pad.vibrator) }
        }
        if (!settingsManager.enableDeviceRumble()) return emptyList()
        return listOf(outputFor(applicationContext.getSystemService(Vibrator::class.java)))
    }

    private fun outputFor(vibrator: Vibrator?): RumbleOutput? {
        if (vibrator == null || !vibrator.hasVibrator()) return null
        val adjustable = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && vibrator.hasAmplitudeControl()
        return RumbleOutput(adjustable, vibrator::cancel) { amplitude ->
            // Rail-menu vibration strength scales every rumble event.
            val scaled =
                (amplitude * settingsManager.vibrationStrengthValue() / 100)
                    .coerceIn(1, 255)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && adjustable) {
                vibrator.vibrate(VibrationEffect.createOneShot(MAX_RUMBLE_DURATION_MS, scaled))
            } else {
                vibrator.vibrate(MAX_RUMBLE_DURATION_MS)
            }
        }
    }

    companion object {
        private const val MAX_RUMBLE_DURATION_MS = 1000L
    }
}
