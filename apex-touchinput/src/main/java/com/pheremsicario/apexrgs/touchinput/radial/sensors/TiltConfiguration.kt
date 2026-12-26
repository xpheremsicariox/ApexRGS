package com.pheremsicario.apexrgs.touchinput.radial.sensors

import android.view.KeyEvent
import com.pheremsicario.apexrgs.touchinput.apex.ApexMotionSource
import java.io.Serializable
import kotlin.math.roundToInt

val TILT_CONFIGURATION_DISABLED = TiltConfiguration.Disabled
val TILT_CONFIGURATION_CROSS = TiltConfiguration.Cross(ApexMotionSource.DPAD)
val TILT_CONFIGURATION_ANALOG_LEFT = TiltConfiguration.Analog(ApexMotionSource.LEFT_STICK)
val TILT_CONFIGURATION_ANALOG_RIGHT = TiltConfiguration.Analog(ApexMotionSource.RIGHT_STICK)
val TILT_CONFIGURATION_L_R = TiltConfiguration.ButtonPair(KeyEvent.KEYCODE_BUTTON_L1, KeyEvent.KEYCODE_BUTTON_R1)
val TILT_CONFIGURATION_L1_R1 = TiltConfiguration.ButtonPair(KeyEvent.KEYCODE_BUTTON_L1, KeyEvent.KEYCODE_BUTTON_R1)
val TILT_CONFIGURATION_L2_R2 = TiltConfiguration.ButtonPair(KeyEvent.KEYCODE_BUTTON_L2, KeyEvent.KEYCODE_BUTTON_R2)

/** Tilt output in Apex engine terms: held keys + motion source values (y down). */
data class ApexTiltState(
    val keys: Set<Int> = emptySet(),
    val directions: Map<Int, Pair<Float, Float>> = emptyMap(),
)

sealed interface TiltConfiguration : Serializable {
    fun process(values: FloatArray): ApexTiltState

    data object Disabled : TiltConfiguration {
        override fun process(values: FloatArray): ApexTiltState = ApexTiltState()
    }

    data class Cross(
        val directionId: Int,
    ) : TiltConfiguration {
        override fun process(values: FloatArray): ApexTiltState {
            val x = values[0].roundToInt().coerceIn(-1, 1).toFloat()
            val y = (-values[1]).roundToInt().coerceIn(-1, 1).toFloat()
            return ApexTiltState(directions = mapOf(directionId to (x to y)))
        }
    }

    data class Analog(
        val directionId: Int,
    ) : TiltConfiguration {
        override fun process(values: FloatArray): ApexTiltState {
            val x = values[0].coerceIn(-1f, 1f)
            val y = (-values[1]).coerceIn(-1f, 1f)
            return ApexTiltState(directions = mapOf(directionId to (x to y)))
        }
    }

    data class ButtonPair(
        val leftButtonId: Int,
        val rightButtonId: Int,
    ) : TiltConfiguration {
        override fun process(values: FloatArray): ApexTiltState {
            val xTilt = values[0]
            val yTilt = values[1]
            val leftPressed = xTilt < -0.75f
            val rightPressed = xTilt > 0.75f
            val bothPressed = !leftPressed && !rightPressed && yTilt < -0.9f
            val keys = mutableSetOf<Int>()
            if (leftPressed || bothPressed) keys += leftButtonId
            if (rightPressed || bothPressed) keys += rightButtonId
            return ApexTiltState(keys = keys)
        }
    }
}
