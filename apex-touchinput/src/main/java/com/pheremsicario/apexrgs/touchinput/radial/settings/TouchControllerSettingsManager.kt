package com.pheremsicario.apexrgs.touchinput.radial.settings

import android.content.SharedPreferences
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.max
import androidx.core.content.edit
import com.pheremsicario.apexrgs.common.compose.pxToDp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json
import java.security.MessageDigest

class TouchControllerSettingsManager(
    private val sharedPreferences: SharedPreferences,
) {
    enum class Orientation {
        PORTRAIT,
        LANDSCAPE,
    }

    enum class Side { BOTH, LEFT, RIGHT }

    /**
     * One hand's cluster. [offsetX]/[offsetY] are free-move offsets as a
     * fraction of the screen (X: +right, Y: +up), on top of the preset
     * position from the layout mode. [hidden] hides the whole cluster.
     */
    @Serializable
    data class Pad(
        val scale: Float,
        val rotation: Float,
        val marginX: Float,
        val marginY: Float,
        val offsetX: Float = 0f,
        val offsetY: Float = 0f,
        val hidden: Boolean = false,
    ) {
        fun normalized(): Pad =
            copy(
                scale = scale.finiteOr(DEFAULT_SCALE).coerceIn(0f, 1f),
                rotation = rotation.finiteOr(DEFAULT_ROTATION).coerceIn(-1f, 1f),
                marginX = marginX.finiteOr(DEFAULT_MARGIN_X).coerceIn(0f, 1f),
                marginY = marginY.finiteOr(DEFAULT_MARGIN_Y).coerceIn(0f, 1f),
                offsetX = clampOffsetX(offsetX),
                offsetY = clampOffsetY(offsetY),
            )
    }

    // Keep the original flat fields so existing layouts continue to apply to both hands.
    // The flat fields are the left pad; [right] overrides the right pad when it differs.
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
        val extraComboFirst: Int? = null,
        val extraComboSecond: Int? = null,
        val numberedShortcuts: Boolean = false,
        val offsetX: Float = 0f,
        val offsetY: Float = 0f,
        val hiddenLeft: Boolean = false,
        /** Individual controls hidden in play, ids from [TouchControlIds]. */
        val hiddenControls: Set<String> = emptySet(),
        /** Hide every touch control in play (the menu button always stays). */
        val hideAll: Boolean = false,
        /**
         * Per-button free-move offsets, ids from [TouchControlIds], as a
         * fraction of the screen (X: +right, Y: +down) on top of the
         * button's normal position. Missing id = normal position.
         */
        val controlOffsets: Map<String, TouchControlOffset> = emptyMap(),
        /** Per-control size multiplier (Apex engine), 0.6..1.8. */
        val controlScales: Map<String, Float> = emptyMap(),
        /**
         * Apex joystick style per stick: false = fixed visible joystick
         * (default, base seen, thumb moves knob), true = floating pop-up
         * joystick that appears where the thumb touches that side.
         */
        val floatingLeftStick: Boolean = false,
        val floatingRightStick: Boolean = false,
        /**
         * Apex engine: left stick also sends D-pad directions.
         * Default OFF: on analog pads (DualShock etc.) mirror ON
         * double-moves in games reading both stick and D-pad.
         * Toggle stays in Controller > Analog for digital games.
         */
        val mirrorStickToDpad: Boolean = false,
        /**
         * Mirror-default generation. Legacy entries (0, written while
         * mirror defaulted ON) migrate mirror to OFF once in
         * [normalized] -- a saved true from that era is
         * indistinguishable from the old forced default. Re-enabling
         * the toggle after upgrade carries the current version and
         * sticks.
         */
        val mirrorDefaultVersion: Int = MIRROR_DEFAULT_VERSION,
        /** Apex engine: radial stick deadzone, 0..0.4. */
        val stickDeadzone: Float = 0.15f,
        /** Apex engine: stick sensitivity multiplier, 0.5..2. */
        val stickSensitivity: Float = 1f,
        /**
         * Pad skin: "apex" (black/red, the default), "ghost"
         * (translucent grey) or "console" (per-system colors/shapes).
         * Original art only.
         */
        val skin: String = SKIN_APEX,
        /**
         * Skin-default generation. Legacy entries (0, written while
         * Ghost was the default) migrate a saved Ghost skin to Apex
         * black/red once in [normalized]; a Ghost/Console choice made
         * after that carries the current version and sticks.
         */
        val skinDefaultVersion: Int = 0,
        /**
         * Button style: shape/spacing family, orthogonal to skin
         * color. "console" (default, console-accurate shapes),
         * "retro", "arcade" or "mobile". Every style draws the
         * D-pad as four separated direction arms/buttons with gaps
         * (Mike: arrows too close together on the connected cross).
         * Lives in the feel entry with skin, so it is per game,
         * orientation-independent, and survives relaunch/rotate.
         */
        val buttonStyle: String = STYLE_CONSOLE,
        /**
         * Pad-scale mapping generation. Legacy entries (0) stored
         * scale under the old 0.7 + 0.6x size mapping whose slider
         * label showed the raw value ("19%"); [normalized] converts
         * them once to the 50-150% / 100%-default mapping, preserving
         * the rendered size, and stamps the current version.
         */
        val scaleVersion: Int = SCALE_VERSION,
        // Existing layouts without this field were edited against the old N64 anchors.
        // copy() keeps the choice stable on the first drag, resize and preset save.
        val classicN64Anchors: Boolean = controlOffsets.isNotEmpty() || controlScales.isNotEmpty(),
    ) {
        fun pad(side: Side): Pad {
            if (side == Side.RIGHT && right != null) return right
            return Pad(scale, rotation, marginX, marginY, offsetX, offsetY, hiddenLeft)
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
            ).normalized()
        }

        /** Restore both pads and all controls without changing shortcuts, style or stick behavior. */
        fun resetButtonLayout(): Settings =
            Settings(
                opacity = opacity,
                comboFirst = comboFirst,
                comboSecond = comboSecond,
                extraComboFirst = extraComboFirst,
                extraComboSecond = extraComboSecond,
                numberedShortcuts = numberedShortcuts,
            ).withFeel(this)

        fun withControlHidden(
            controlId: String,
            hidden: Boolean,
        ): Settings =
            copy(
                hiddenControls =
                    if (hidden) hiddenControls + controlId else hiddenControls - controlId,
            )

        fun isControlHidden(controlId: String): Boolean = hideAll || controlId in hiddenControls

        fun offsetFor(controlId: String): TouchControlOffset =
            controlOffsets[controlId]?.normalized() ?: TouchControlOffset()

        fun scaleFor(controlId: String): Float = (controlScales[controlId] ?: 1f).finiteOr(1f).coerceIn(0.6f, 1.8f)

        fun withControlScale(
            controlId: String,
            scale: Float,
        ): Settings {
            val clean = scale.finiteOr(1f).coerceIn(0.6f, 1.8f)
            return copy(
                controlScales =
                    if (clean == 1f) {
                        controlScales - controlId
                    } else {
                        controlScales + (controlId to clean)
                    },
            )
        }

        /** Set one button's offset; a zero offset removes the entry. */
        fun withControlOffset(
            controlId: String,
            offset: TouchControlOffset,
        ): Settings {
            val clean = offset.normalized()
            return copy(
                controlOffsets =
                    if (clean.isZero()) {
                        controlOffsets - controlId
                    } else {
                        controlOffsets + (controlId to clean)
                    },
            )
        }

        /** Drag one button by a screen-fraction delta, clamped on-screen. */
        fun withControlMoved(
            controlId: String,
            deltaX: Float,
            deltaY: Float,
            snap: Boolean = false,
        ): Settings {
            val current = offsetFor(controlId)
            var newX = current.x + deltaX.finiteOr(0f)
            var newY = current.y + deltaY.finiteOr(0f)
            if (snap) {
                newX = snapOffset(newX)
                newY = snapOffset(newY)
            }
            return withControlOffset(controlId, TouchControlOffset(newX, newY))
        }

        fun normalized(): Settings {
            val rawLeft = pad(Side.LEFT).normalized()
            val rawRight = pad(Side.RIGHT).normalized()
            val migrateScale = scaleVersion < SCALE_VERSION
            val left =
                if (migrateScale) {
                    rawLeft.copy(scale = migrateLegacyScale(rawLeft.scale))
                } else {
                    rawLeft
                }
            val rightPad =
                if (migrateScale) {
                    rawRight.copy(scale = migrateLegacyScale(rawRight.scale))
                } else {
                    rawRight
                }
            return withPads(left, rightPad).copy(
                scaleVersion = maxOf(scaleVersion, SCALE_VERSION),
                opacity = opacity.finiteOr(1f).coerceIn(0.25f, 1f),
                hiddenControls = hiddenControls.filter { it.isNotBlank() }.toSet(),
                controlOffsets =
                    controlOffsets
                        .filterKeys { it.isNotBlank() }
                        .mapValues { it.value.normalized() }
                        .filterValues { !it.isZero() },
                controlScales =
                    controlScales
                        .filterKeys { it.isNotBlank() }
                        .mapValues { it.value.finiteOr(1f).coerceIn(0.6f, 1.8f) }
                        .filterValues { it != 1f },
                stickDeadzone = stickDeadzone.finiteOr(0.15f).coerceIn(0f, 0.4f),
                stickSensitivity = stickSensitivity.finiteOr(1f).coerceIn(0.5f, 2f),
                skin =
                    when {
                        skin !in SKINS -> SKIN_APEX
                        skinDefaultVersion < SKIN_DEFAULT_VERSION && skin == SKIN_GHOST ->
                            SKIN_APEX
                        else -> skin
                    },
                skinDefaultVersion = maxOf(skinDefaultVersion, SKIN_DEFAULT_VERSION),
                buttonStyle = if (buttonStyle in BUTTON_STYLES) buttonStyle else STYLE_CONSOLE,
                mirrorStickToDpad =
                    if (mirrorDefaultVersion < MIRROR_DEFAULT_VERSION) false else mirrorStickToDpad,
                mirrorDefaultVersion = maxOf(mirrorDefaultVersion, MIRROR_DEFAULT_VERSION),
            )
        }

        /**
         * Input-feel fields only (mirror, diagonals, floating sticks,
         * deadzone, sensitivity, skin). These live in an
         * orientation-independent entry so rotating the phone can never
         * silently change how the stick behaves; positions, sizes and
         * hidden state stay per orientation.
         */
        fun feelOnly(): Settings =
            Settings(
                allowDiagonals = allowDiagonals,
                floatingLeftStick = floatingLeftStick,
                floatingRightStick = floatingRightStick,
                mirrorStickToDpad = mirrorStickToDpad,
                mirrorDefaultVersion = mirrorDefaultVersion,
                stickDeadzone = stickDeadzone,
                stickSensitivity = stickSensitivity,
                skin = skin,
                skinDefaultVersion = skinDefaultVersion,
                buttonStyle = buttonStyle,
            )

        fun withFeel(feel: Settings): Settings =
            copy(
                allowDiagonals = feel.allowDiagonals,
                floatingLeftStick = feel.floatingLeftStick,
                floatingRightStick = feel.floatingRightStick,
                mirrorStickToDpad = feel.mirrorStickToDpad,
                mirrorDefaultVersion = feel.mirrorDefaultVersion,
                stickDeadzone = feel.stickDeadzone,
                stickSensitivity = feel.stickSensitivity,
                skin = feel.skin,
                skinDefaultVersion = feel.skinDefaultVersion,
                buttonStyle = feel.buttonStyle,
            )

        private fun withPads(
            left: Pad,
            right: Pad,
        ) = copy(
            scale = left.scale,
            rotation = left.rotation,
            marginX = left.marginX,
            marginY = left.marginY,
            offsetX = left.offsetX,
            offsetY = left.offsetY,
            hiddenLeft = left.hidden,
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
    private val cachedPresets = mutableMapOf<String, MutableStateFlow<Map<String, Settings>>>()

    private fun settingsFlow(key: String): MutableStateFlow<Settings?> =
        cachedSettings.getOrPut(key) {
            val current =
                sharedPreferences
                    .getString(key, null)
                    ?.let { decodeSettings(it) }
            MutableStateFlow(current)
        }

    /**
     * Settings for [gameKey] when given, falling back to the per-system
     * default, then to the built-in default. Editing writes only the game
     * key, so one game's layout never bleeds into another game.
     */
    fun observeSettings(
        touchControllerID: TouchControllerID,
        orientation: Orientation,
        density: Density,
        insets: WindowInsets,
        gameKey: String? = null,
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
        val systemFlow = settingsFlow(preferenceKey(touchControllerID, orientation, null))
        val systemFeelFlow = settingsFlow(feelKey(touchControllerID, null))
        if (gameKey == null) {
            return combine(systemFlow, systemFeelFlow) { system, feel ->
                val resolved = resolveSettings(null, system, defaultSettings)
                if (feel == null) resolved else resolved.withFeel(feel)
            }
        }
        val gameFlow = settingsFlow(preferenceKey(touchControllerID, orientation, gameKey))
        val gameFeelFlow = settingsFlow(feelKey(touchControllerID, gameKey))
        return combine(gameFlow, systemFlow, gameFeelFlow, systemFeelFlow) { game, system, gameFeel, systemFeel ->
            val resolved = resolveSettings(game, system, defaultSettings)
            val feel = gameFeel ?: systemFeel
            if (feel == null) resolved else resolved.withFeel(feel)
        }
    }

    suspend fun storeSettings(
        touchControllerID: TouchControllerID,
        orientation: Orientation,
        settings: Settings,
        gameKey: String? = null,
    ) {
        val normalized = settings.normalized()
        persist(preferenceKey(touchControllerID, orientation, gameKey), normalized)
        // Feel is orientation-independent: one entry per game/system,
        // whichever way the phone is held when it is edited.
        persist(feelKey(touchControllerID, gameKey), normalized.feelOnly())
    }

    /** Clears the game layout (falls back to system) or, with no [gameKey], the system default. */
    suspend fun resetSettings(
        touchControllerID: TouchControllerID,
        orientation: Orientation,
        gameKey: String? = null,
    ) {
        persist(preferenceKey(touchControllerID, orientation, gameKey), null)
        persist(feelKey(touchControllerID, gameKey), null)
    }

    fun observePresets(
        touchControllerID: TouchControllerID,
        orientation: Orientation,
    ): Flow<Map<String, Settings>> = presetsFlow(presetKey(touchControllerID, orientation))

    suspend fun savePreset(
        touchControllerID: TouchControllerID,
        orientation: Orientation,
        name: String,
        settings: Settings,
    ) {
        val cleanName = name.trim()
        if (cleanName.isEmpty()) return
        updatePresets(touchControllerID, orientation) { it + (cleanName to settings.normalized()) }
    }

    suspend fun deletePreset(
        touchControllerID: TouchControllerID,
        orientation: Orientation,
        name: String,
    ) {
        updatePresets(touchControllerID, orientation) { it - name }
    }

    suspend fun duplicatePreset(
        touchControllerID: TouchControllerID,
        orientation: Orientation,
        name: String,
    ) {
        updatePresets(touchControllerID, orientation) { duplicatePresetMap(it, name) }
    }

    private fun presetsFlow(key: String): MutableStateFlow<Map<String, Settings>> =
        cachedPresets.getOrPut(key) {
            val current =
                sharedPreferences
                    .getString(key, null)
                    ?.let { decodePresets(it) }
                    ?: emptyMap()
            MutableStateFlow(current)
        }

    private suspend fun updatePresets(
        touchControllerID: TouchControllerID,
        orientation: Orientation,
        change: (Map<String, Settings>) -> Map<String, Settings>,
    ) {
        val key = presetKey(touchControllerID, orientation)
        val cached = presetsFlow(key)
        val updated = change(cached.value)
        if (updated == cached.value) return
        cached.value = updated
        writeMutex.withLock {
            if (cached.value != updated) return
            withContext(Dispatchers.IO) {
                sharedPreferences.edit {
                    if (updated.isEmpty()) {
                        remove(key)
                    } else {
                        putString(key, encodePresets(updated))
                    }
                }
            }
        }
    }

    private suspend fun persist(
        key: String,
        settings: Settings?,
    ) {
        val cached = cachedSettings.getOrPut(key) { MutableStateFlow(settings) }
        if (cached.value == settings) return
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

        /** Current pad-scale mapping generation; see Settings.scaleVersion. */
        const val SCALE_VERSION = 1

        /**
         * Old 0.7 + 0.6x mapping to new 0.5 + x (50-150%, 100% at
         * the 0.5 default), preserving rendered size. Mirrors
         * ApexLayoutMath.migrateLegacyPadScale.
         */
        fun migrateLegacyScale(legacy: Float): Float = (0.2f + 0.6f * legacy.coerceIn(0f, 1f)).coerceIn(0f, 1f)

        const val DEFAULT_ROTATION = 0.0f
        const val DEFAULT_MARGIN_X = 0.0f
        const val DEFAULT_MARGIN_Y = 0.0f

        const val MAX_ROTATION = 45f
        const val MIN_SCALE = 0.75f
        const val MAX_SCALE = 1.5f

        const val MAX_MARGINS = 96f

        // Free-move limits: clusters can cross most of the screen but never
        // be dragged fully off it.
        const val MIN_OFFSET_X = -0.45f
        const val MAX_OFFSET_X = 0.45f
        const val MIN_OFFSET_Y = -0.05f
        const val MAX_OFFSET_Y = 0.65f

        fun clampOffsetX(value: Float): Float = value.finiteOr(0f).coerceIn(MIN_OFFSET_X, MAX_OFFSET_X)

        fun clampOffsetY(value: Float): Float = value.finiteOr(0f).coerceIn(MIN_OFFSET_Y, MAX_OFFSET_Y)

        /** Snap a free-move offset to a coarse grid when snap is on. */
        fun snapOffset(value: Float): Float = (value / SNAP_STEP).let { kotlin.math.round(it) * SNAP_STEP }

        private const val SNAP_STEP = 0.025f

        fun resolveSettings(
            game: Settings?,
            system: Settings?,
            default: Settings,
        ): Settings = (game ?: system ?: default).normalized()

        const val SKIN_CONSOLE = "console"
        const val SKIN_APEX = "apex"
        const val SKIN_GHOST = "ghost"
        val SKINS = setOf(SKIN_CONSOLE, SKIN_APEX, SKIN_GHOST)

        /** Bump when the default skin changes; see Settings.skinDefaultVersion. */
        const val SKIN_DEFAULT_VERSION = 2

        /** Bump when the mirror default changes; see Settings.mirrorDefaultVersion. */
        const val MIRROR_DEFAULT_VERSION = 1

        const val STYLE_RETRO = "retro"
        const val STYLE_ARCADE = "arcade"
        const val STYLE_CONSOLE = "console"
        const val STYLE_MOBILE = "mobile"
        val BUTTON_STYLES = setOf(STYLE_RETRO, STYLE_ARCADE, STYLE_CONSOLE, STYLE_MOBILE)

        /** Orientation-independent input-feel entry for a game/system. */
        fun feelKey(
            controllerID: TouchControllerID,
            gameKey: String?,
        ): String {
            val base = "touch_controller_feel_$controllerID"
            if (gameKey.isNullOrBlank()) return base
            return "${base}_game_${hashKey(gameKey)}"
        }

        fun preferenceKey(
            controllerID: TouchControllerID,
            orientation: Orientation,
            gameKey: String?,
        ): String {
            val base = "touch_controller_settings_${controllerID}_${orientation.ordinal}"
            if (gameKey.isNullOrBlank()) return base
            return "${base}_game_${hashKey(gameKey)}"
        }

        fun presetKey(
            controllerID: TouchControllerID,
            orientation: Orientation,
        ): String = "touch_controller_presets_${controllerID}_${orientation.ordinal}"

        /** Stable short hash so long file URIs stay out of preference keys. */
        fun hashKey(gameKey: String): String =
            MessageDigest
                .getInstance("SHA-256")
                .digest(gameKey.toByteArray(Charsets.UTF_8))
                .joinToString("") { "%02x".format(it) }
                .take(32)

        fun decodeSettings(raw: String): Settings? =
            runCatching { Json.decodeFromString(Settings.serializer(), raw) }
                .getOrNull()
                ?.let { decoded ->
                    // Entries saved before the scaleVersion field
                    // existed carry legacy pad-scale values; fresh
                    // Settings default to the current version, so
                    // absence in the raw JSON is the legacy marker.
                    decoded.copy(
                        scaleVersion = if ("\"scaleVersion\"" in raw) decoded.scaleVersion else 0,
                        mirrorDefaultVersion =
                            if ("\"mirrorDefaultVersion\"" in raw) decoded.mirrorDefaultVersion else 0,
                    )
                }?.normalized()

        fun encodePresets(presets: Map<String, Settings>): String =
            Json.encodeToString(
                MapSerializer(String.serializer(), Settings.serializer()),
                presets.mapValues { it.value.normalized() },
            )

        fun decodePresets(raw: String): Map<String, Settings> =
            runCatching {
                Json.decodeFromString(
                    MapSerializer(String.serializer(), Settings.serializer()),
                    raw,
                )
            }.getOrNull()
                ?.filterKeys { it.isNotBlank() }
                ?.mapValues { (_, preset) ->
                    // Same legacy marker as decodeSettings: preset
                    // maps saved before scaleVersion existed hold
                    // legacy pad-scale values throughout.
                    if ("\"scaleVersion\"" in raw) {
                        preset.normalized()
                    } else {
                        preset.copy(scaleVersion = 0).normalized()
                    }
                }
                ?: emptyMap()

        fun duplicatePresetMap(
            presets: Map<String, Settings>,
            name: String,
        ): Map<String, Settings> {
            val original = presets[name] ?: return presets
            var candidate = "$name copy"
            var suffix = 2
            while (candidate in presets) {
                candidate = "$name copy $suffix"
                suffix++
            }
            return presets + (candidate to original)
        }

        private fun Float.finiteOr(fallback: Float): Float = if (isFinite()) this else fallback
    }
}

/**
 * One button's free-move offset as a fraction of the screen
 * (X: +right, Y: +down). Clamped so a button can cross the screen
 * but never be dragged fully off it.
 */
@Serializable
data class TouchControlOffset(
    val x: Float = 0f,
    val y: Float = 0f,
) {
    fun isZero(): Boolean = x == 0f && y == 0f

    fun normalized(): TouchControlOffset =
        TouchControlOffset(
            x = if (x.isFinite()) x.coerceIn(-MAX_CONTROL_OFFSET, MAX_CONTROL_OFFSET) else 0f,
            y = if (y.isFinite()) y.coerceIn(-MAX_CONTROL_OFFSET, MAX_CONTROL_OFFSET) else 0f,
        )

    companion object {
        // Allow crossing the whole screen. ApexLayoutMath keeps button edges inside the safe area.
        const val MAX_CONTROL_OFFSET = 1f
    }
}

/**
 * Stable ids for individually hideable/movable touch controls. Every
 * rendered button/cluster must resolve to a unique id: two controls
 * sharing an id move, hide and outline together. Unknown motion
 * sources therefore keep their own id instead of collapsing onto the
 * D-pad/left stick.
 */
object TouchControlIds {
    fun key(keyCode: Int): String = "key:$keyCode"

    /**
     * Id for one rendered instance of a key that a layout shows twice
     * (for example the two N64 Z buttons, both KEYCODE_BUTTON_L2), so
     * each instance moves/hides on its own. The plain [key] id stays
     * with the primary instance, so offsets/hidden saved before the
     * split keep applying there and the extra instance starts at its
     * default spot.
     */
    fun keyInstance(
        keyCode: Int,
        instance: String,
    ): String = "key:$keyCode:$instance"

    const val DPAD = "cross:dpad"
    const val C_BUTTONS = "cross:cbuttons"
    const val LEFT_STICK = "stick:left"
    const val RIGHT_STICK = "stick:right"

    /**
     * Motion source ids from ApexMotionSource, mapped to edit ids.
     * Source 2 is the right-stick axes: as a discrete cross that is the
     * N64 C-buttons cluster, not the D-pad. Source 4 is the right
     * D-pad, also C-buttons. Sources 0/3 are the (left) D-pad. A saved
     * "cross:dpad" offset/hidden from before this split stays with the
     * D-pad; the C-buttons return to their default spot.
     */
    fun cross(sourceId: Int): String =
        when (sourceId) {
            0, 3 -> DPAD
            2, 4 -> C_BUTTONS
            else -> "cross:$sourceId"
        }

    fun stick(sourceId: Int): String =
        when (sourceId) {
            1 -> LEFT_STICK
            2 -> RIGHT_STICK
            else -> "stick:$sourceId"
        }
}
