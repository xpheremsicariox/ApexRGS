package com.pheremsicario.apexrgs.touchinput.radial.sensors

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.view.Surface
import android.view.WindowManager
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.conflate

class TiltSensor(context: Context) {
    private val sensorManager = context.getSystemService(Context.SENSOR_SERVICE) as SensorManager
    private val sensor = sensorManager.getDefaultSensor(Sensor.TYPE_GAME_ROTATION_VECTOR)
    private val display = (context.getSystemService(Context.WINDOW_SERVICE) as WindowManager).defaultDisplay

    fun isAvailable(): Boolean = sensor != null

    fun getTiltEvents(sensitivity: Float): Flow<FloatArray> =
        callbackFlow {
            trySend(floatArrayOf(0f, 0f))
            val source = sensor
            if (source == null) {
                close()
                return@callbackFlow
            }
            val motion = TiltMotion(sensitivity)
            val matrix = FloatArray(9)
            val remapped = FloatArray(9)
            val angles = FloatArray(3)
            val listener =
                object : SensorEventListener {
                    override fun onAccuracyChanged(
                        sensor: Sensor?,
                        accuracy: Int,
                    ) = Unit

                    override fun onSensorChanged(event: SensorEvent) {
                        val rotation = display.rotation
                        SensorManager.getRotationMatrixFromVector(matrix, event.values)
                        val axes = AXES.getValue(rotation)
                        SensorManager.remapCoordinateSystem(matrix, axes.first, axes.second, remapped)
                        SensorManager.getOrientation(remapped, angles)
                        motion.update(rotation, angles[2], angles[1])?.let { trySend(it) }
                    }
                }
            if (!sensorManager.registerListener(listener, source, SensorManager.SENSOR_DELAY_GAME)) close()
            awaitClose { sensorManager.unregisterListener(listener) }
        }.conflate()

    private companion object {
        val AXES =
            mapOf(
                Surface.ROTATION_0 to (SensorManager.AXIS_X to SensorManager.AXIS_Y),
                Surface.ROTATION_90 to (SensorManager.AXIS_Y to SensorManager.AXIS_MINUS_X),
                Surface.ROTATION_180 to (SensorManager.AXIS_MINUS_X to SensorManager.AXIS_MINUS_Y),
                Surface.ROTATION_270 to (SensorManager.AXIS_MINUS_Y to SensorManager.AXIS_X),
            )
    }
}
