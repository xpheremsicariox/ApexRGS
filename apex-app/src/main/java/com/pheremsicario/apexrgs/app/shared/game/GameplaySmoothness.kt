package com.pheremsicario.apexrgs.app.shared.game

/**
 * Phase 10 decisions that can be proven without a device.
 */
object GameplaySmoothness {
    // Most cores present at about 60 Hz. Declaring that fixed source rate
    // lets Android pace the game surface evenly on high-refresh panels.
    const val CORE_FRAME_RATE = 60f

    /**
     * The player's explicit low-latency setting is respected on every
     * system and profile. It used to be silently forced off for
     * GameCube/Dreamcast, the speed profile and low-RAM devices while
     * the toggle still showed on, which read as a fake toggle. The
     * setting defaults off (stable buffer, less crackle risk); turning
     * it on is the player's call, and the settings subtitle says to
     * turn it back off if sound crackles, stutters or drops out.
     * Native underrun recovery now absorbs buffer stalls instead of
     * the app second-guessing the setting.
     */
    fun resolveLowLatencyAudio(userEnabled: Boolean): Boolean = userEnabled
}
