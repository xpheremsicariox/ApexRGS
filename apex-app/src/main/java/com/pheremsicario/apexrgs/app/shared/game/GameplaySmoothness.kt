package com.pheremsicario.apexrgs.app.shared.game

/**
 * Phase 10 decisions that can be proven without a device.
 */
object GameplaySmoothness {
    // Most cores present at about 60 Hz. Declaring that fixed source rate
    // lets Android pace the game surface evenly on high-refresh panels.
    const val CORE_FRAME_RATE = 60f

    /**
     * Low-latency audio uses a smaller buffer. That buffer is the first thing
     * to underrun — audible as crackling — when a low-RAM phone or a demanding
     * game in the speed profile cannot refill it on time, so those sessions
     * keep the stable buffer even if the setting is on. Everywhere else the
     * player's setting is respected exactly.
     */
    fun resolveLowLatencyAudio(
        userEnabled: Boolean,
        lowRamDevice: Boolean,
        speedProfile: Boolean,
    ): Boolean = userEnabled && !lowRamDevice && !speedProfile
}
