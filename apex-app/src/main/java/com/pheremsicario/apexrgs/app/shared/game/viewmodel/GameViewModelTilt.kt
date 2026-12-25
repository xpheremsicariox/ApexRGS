package com.pheremsicario.apexrgs.app.shared.game.viewmodel

import android.content.Context
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import com.pheremsicario.apexrgs.app.mobile.feature.settings.SettingsManager
import com.pheremsicario.apexrgs.touchinput.radial.sensors.ApexTiltState
import com.pheremsicario.apexrgs.touchinput.radial.sensors.TiltConfiguration
import com.pheremsicario.apexrgs.touchinput.radial.sensors.TiltSensor
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map

@OptIn(ExperimentalCoroutinesApi::class)
class GameViewModelTilt(
    appContext: Context,
    private val settingsManager: SettingsManager,
) : DefaultLifecycleObserver {
    private val tiltSensor by lazy { TiltSensor(appContext) }
    private val resumed = MutableStateFlow(false)
    private val tiltConfiguration = MutableStateFlow<TiltConfiguration>(TiltConfiguration.Disabled)

    override fun onResume(owner: LifecycleOwner) {
        super.onResume(owner)
        resumed.value = true
    }

    override fun onPause(owner: LifecycleOwner) {
        super.onPause(owner)
        resumed.value = false
    }

    fun changeTiltConfiguration(configuration: TiltConfiguration) {
        // Tilt/gyro control removed (joysticks only). Ignore stale
        // menu results from older builds; sensor never activates.
        tiltConfiguration.value = TiltConfiguration.Disabled
    }

    fun getTiltConfiguration(): Flow<TiltConfiguration> = tiltConfiguration

    fun isTiltAvailable() = tiltSensor.isAvailable()

    fun getSimulatedTiltEvents(): Flow<ApexTiltState> =
        combine(tiltConfiguration, resumed) { config, active ->
            if (active) config else TiltConfiguration.Disabled
        }.distinctUntilChanged()
            .flatMapLatest { config ->
                if (config is TiltConfiguration.Disabled) {
                    flowOf(ApexTiltState())
                } else {
                    tiltSensor
                        .getTiltEvents(settingsManager.tiltSensitivity())
                        .map { config.process(it) }
                        .distinctUntilChanged()
                }
            }
}
