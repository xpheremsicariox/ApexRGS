package com.pheremsicario.apexrgs.lib.controller

import java.security.MessageDigest

/**
 * Shared preference keys for the selected controller type.
 *
 * Lives in the shared library (not the app module) because core
 * variable loading must resolve the same per-game pad selection:
 * PCSX ReARMed decides the emulated pad from its own
 * `pcsx_rearmed_pad1type` core option, so the frontend pad choice
 * has to be injected into the variables handed to the core at load
 * (see CoreVariablesManager). One key format, one hash, no drift
 * between the menu that writes the choice and the loader that
 * reads it.
 */
object ControllerTypePrefs {
    fun sharedPreferencesId(
        systemId: String,
        coreName: String,
        port: Int,
    ): String = "pref_key_controller_type_${systemId}_${coreName}_$port"

    fun gameSharedPreferencesId(
        systemId: String,
        coreName: String,
        port: Int,
        gameKey: String,
    ): String = "${sharedPreferencesId(systemId, coreName, port)}_game_${hashKey(gameKey)}"

    /** Stable short hash so long file URIs stay out of preference keys. */
    fun hashKey(gameKey: String): String =
        MessageDigest
            .getInstance("SHA-256")
            .digest(gameKey.toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }
            .take(32)

    /**
     * Per-game choice wins, then the legacy system+core+port
     * choice, then the first offered config (the system default --
     * DualShock for PSX). Names that no longer exist fall through.
     */
    fun pickName(
        offeredNames: List<String>,
        perGameName: String?,
        legacyName: String?,
    ): String? =
        offeredNames.firstOrNull { it == perGameName }
            ?: offeredNames.firstOrNull { it == legacyName }
            ?: offeredNames.firstOrNull()
}
