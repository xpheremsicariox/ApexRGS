package com.pheremsicario.apexrgs.app.shared.settings

import android.content.SharedPreferences
import com.pheremsicario.apexrgs.lib.controller.ControllerTypePrefs
import com.pheremsicario.apexrgs.lib.library.SystemID

/**
 * Per-game settings reset and last-launch crash flag, shared by the
 * library game sheet and the pre-launch settings screen. The same
 * preference keys the in-game menu edits are the ones reset here —
 * no parallel definitions.
 */
object GameSettingsReset {
    /** Every per-game settings key reset removes for this game. */
    fun keys(
        system: SystemID,
        gameKey: String,
    ): List<String> =
        if (system == SystemID.PS2_DISC) {
            val keys = Ps2Graphics.Keys(gameKey)
            listOf(
                keys.profile,
                keys.presetBase,
                keys.aspectRatio,
                keys.deinterlacing,
                keys.renderer,
                keys.swThreads,
                keys.showFps,
                keys.fastBoot,
                keys.autoTuning,
                keys.autoTuningState,
            ) + keys.ownedKeys()
        } else {
            listOf(PerformanceProfile.forGameKey(system, gameKey))
        }

    /**
     * Back to defaults: preset/profile and every per-game row are
     * removed (renderer back to Auto, Clock Speed back to the global
     * default), so the next launch resolves Auto/core defaults again
     * and a bad renderer choice can never lock a game out. Saves,
     * cheats, name and cover are not settings and stay. The crash
     * flag is cleared too: resetting is the acknowledgement.
     */
    fun reset(
        prefs: SharedPreferences,
        system: SystemID,
        gameKey: String,
    ) {
        val editor = prefs.edit()
        keys(system, gameKey).forEach { editor.remove(it) }
        editor.remove(LaunchCrashFlag.preferenceKey(gameKey))
        // Commit: the game process must see the reset on next launch.
        editor.commit()
    }
}

/**
 * Launch-started vs clean-exit flag per game. Started is committed
 * synchronously before the game process launches, so a native crash
 * cannot lose it; only a clean RESULT_OK finish marks it clean. A
 * flag still reading "started" when the sheet opens means the last
 * launch never exited cleanly.
 */
object LaunchCrashFlag {
    fun preferenceKey(gameKey: String): String = "launch_state_${ControllerTypePrefs.hashKey(gameKey)}"

    fun markStarted(
        prefs: SharedPreferences,
        gameKey: String,
        timestampMs: Long = System.currentTimeMillis(),
    ) {
        prefs.edit().putString(preferenceKey(gameKey), "started:$timestampMs").commit()
    }

    fun markCleanExit(
        prefs: SharedPreferences,
        gameKey: String,
        timestampMs: Long = System.currentTimeMillis(),
    ) {
        prefs.edit().putString(preferenceKey(gameKey), "clean:$timestampMs").commit()
    }

    fun lastLaunchCrashed(
        prefs: SharedPreferences,
        gameKey: String,
    ): Boolean = prefs.getString(preferenceKey(gameKey), null)?.startsWith("started:") == true
}
