package com.pheremsicario.apexrgs.app.shared.settings

/**
 * Phase 13: compatibility helpers.
 * - Game detection: unambiguous ROM extensions map to a system hint;
 *   shared extensions (iso/bin/zip) return null so the scanner, not a
 *   guess, decides.
 * - Controller: recognise gamepad/joystick/dpad input sources.
 * - Crash handling: bounded recovery instead of crash-looping.
 * Source values mirror android.view.InputDevice SOURCE_* constants.
 */
object CompatibilityGuard {
    const val SOURCE_DPAD = 0x00000201
    const val SOURCE_GAMEPAD = 0x00000401
    const val SOURCE_JOYSTICK = 0x01000010

    private val systemByExtension =
        mapOf(
            "nes" to "nes",
            "fds" to "nes",
            "smc" to "snes",
            "sfc" to "snes",
            "gb" to "gb",
            "gbc" to "gbc",
            "gba" to "gba",
            "n64" to "n64",
            "z64" to "n64",
            "v64" to "n64",
            "nds" to "nds",
            "md" to "genesis",
            "gen" to "genesis",
            "smd" to "genesis",
            "sms" to "sms",
            "gg" to "gg",
            "pce" to "pce",
            "ws" to "ws",
            "wsc" to "ws",
            "ngp" to "ngp",
            "ngc" to "ngp",
            "a26" to "atari2600",
            "lnx" to "lynx",
            "vb" to "virtualboy",
        )

    fun systemHintForFileName(fileName: String): String? {
        val ext = fileName.substringAfterLast('.', "").lowercase().trim()
        if (ext.isEmpty() || ext == fileName.lowercase()) return null
        return systemByExtension[ext]
    }

    fun isControllerSource(source: Int): Boolean =
        source and SOURCE_GAMEPAD == SOURCE_GAMEPAD ||
            source and SOURCE_JOYSTICK == SOURCE_JOYSTICK ||
            source and SOURCE_DPAD == SOURCE_DPAD

    enum class CrashAction { RETRY_SAFE_PROFILE, CLEAR_SAVED_STATE, GIVE_UP }

    /** Bounded recovery: 1st crash retry safe, 2nd clear state, then stop. */
    fun crashAction(consecutiveCrashes: Int): CrashAction =
        when {
            consecutiveCrashes <= 1 -> CrashAction.RETRY_SAFE_PROFILE
            consecutiveCrashes == 2 -> CrashAction.CLEAR_SAVED_STATE
            else -> CrashAction.GIVE_UP
        }
}
