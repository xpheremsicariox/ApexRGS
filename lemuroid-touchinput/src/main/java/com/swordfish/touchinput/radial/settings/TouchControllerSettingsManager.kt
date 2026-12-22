package com.swordfish.touchinput.radial.settings

import android.content.SharedPreferences
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.max
import androidx.core.content.edit
import com.swordfish.lemuroid.common.compose.pxToDp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

class TouchControllerSettingsManager(private val sharedPreferences: SharedPreferences) {
    enum class Orientation {
        PORTRAIT,
        LANDSCAPE,
    }

    enum class Side { BOTH, LEFT, RIGHT }

    @Serializable
    data class Pad(val scale: Float, val rotation: Float, val marginX: Float, val marginY: Float)

    // Keep the original flat fields so existing layouts continue to apply to both hands.
    @Serializable
    data class Settings(
        val scale: Float = DEFAULT_SCALE,
        val rotation: Float = DEFAULT_ROTATION,
        val marginX: Float = DEFAULT_MARGIN_X,
        val marginY: Float = DEFAULT_MARGIN_Y,
        val right: Pad? = null,
        val allowDiagonals: Boolean = true,
        val opacity: Float = 1f,
        val comboFirst: Int? = null,
        val comboSecond: Int? = null,
    ) {
        fun pad(side: Side): Pad {
            if (side == Side.RIGHT && right != null) return right
            return Pad(scale, rotation, marginX, marginY)
        }

        fun forRightHand(): Settings = if (right == null) this else withPads(right, right)

        fun edit(
            side: Side,
            change: (Pad) -> Pad,
        ): Settings {
            val left = pad(Side.LEFT)
            val right = pad(Side.RIGHT)
            return withPads(
                if (side == Side.RIGHT) left else change(left),
                if (side == Side.LEFT) right else change(right),
            )
        }

        private fun withPads(
            left: Pad,
            right: Pad,
        ) = copy(
            scale = left.scale,
            rotation = left.rotation,
            marginX = left.marginX,
            marginY = left.marginY,
            right = right.takeUnless { it == left },
        )
    }

    private fun computeInsetsPaddings(
        density: Density,
        insets: WindowInsets,
    ): PaddingValues {
        val result =
            PaddingValues(
                insets.getLeft(density, layoutDirection = LayoutDirection.Ltr).pxToDp(density),
                insets.getTop(density).pxToDp(density),
                insets.getRight(density, layoutDirection = LayoutDirection.Ltr).pxToDp(density),
                insets.getBottom(density).pxToDp(density),
            )
        return result
    }

    private val writeMutex = Mutex()
    private val cachedSettings = mutableMapOf<String, MutableStateFlow<Settings?>>()

    fun observeSettings(
        touchControllerID: TouchControllerID,
        orientation: Orientation,
        density: Density,
        insets: WindowInsets,
    ): Flow<Settings> {
        val paddings = computeInsetsPaddings(density, insets)
        val horizontalPadding =
            max(
                paddings.calculateLeftPadding(LayoutDirection.Ltr),
                paddings.calculateRightPadding(LayoutDirection.Ltr),
            )
        val verticalPadding = paddings.calculateBottomPadding()
        val defaultSettings =
            Settings(
                scale = DEFAULT_SCALE,
                rotation = DEFAULT_ROTATION,
                marginX = horizontalPadding.value / MAX_MARGINS,
                marginY = verticalPadding.value / MAX_MARGINS,
            )
        val settingsKey = getPreferenceString(touchControllerID, orientation)
        val cachedStateFlow =
            cachedSettings.getOrPut(settingsKey) {
                val currentSettings =
                    sharedPreferences.getString(settingsKey, null)
                        ?.let { runCatching { Json.decodeFromString(Settings.serializer(), it) }.getOrNull() }

                MutableStateFlow(currentSettings)
            }
        return cachedStateFlow.map { it ?: defaultSettings }
    }

    suspend fun storeSettings(
        touchControllerID: TouchControllerID,
        orientation: Orientation,
        settings: Settings,
    ) {
        persist(getPreferenceString(touchControllerID, orientation), settings)
    }

    suspend fun resetSettings(
        touchControllerID: TouchControllerID,
        orientation: Orientation,
    ) {
        persist(getPreferenceString(touchControllerID, orientation), null)
    }

    private suspend fun persist(
        key: String,
        settings: Settings?,
    ) {
        val cached = cachedSettings.getOrPut(key) { MutableStateFlow(settings) }
        cached.value = settings
        // Preview immediately, but never let a slow slider write overwrite a newer edit or reset.
        writeMutex.withLock {
            if (cached.value != settings) return
            withContext(Dispatchers.IO) {
                sharedPreferences.edit {
                    if (settings == null) {
                        remove(key)
                    } else {
                        putString(key, Json.encodeToString(Settings.serializer(), settings))
                    }
                }
            }
        }
    }

    companion object {
        const val DEFAULT_SCALE = 0.5f
        const val DEFAULT_ROTATION = 0.0f
        const val DEFAULT_MARGIN_X = 0.0f
        const val DEFAULT_MARGIN_Y = 0.0f

        const val MAX_ROTATION = 45f
        const val MIN_SCALE = 0.75f
        const val MAX_SCALE = 1.5f

        const val MAX_MARGINS = 96f
    }

    private fun getPreferenceString(
        controllerID: TouchControllerID,
        orientation: Orientation,
    ): String {
        return "touch_controller_settings_${controllerID}_${orientation.ordinal}"
    }
}
