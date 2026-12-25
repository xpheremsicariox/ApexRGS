package com.swordfish.lemuroid.app.shared.settings

import android.content.SharedPreferences
import com.swordfish.lemuroid.lib.controller.ControllerConfig
import com.swordfish.lemuroid.lib.library.CoreID
import com.swordfish.lemuroid.lib.library.SystemCoreConfig
import com.swordfish.lemuroid.lib.library.SystemID
import dagger.Lazy
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.security.MessageDigest

class ControllerConfigsManager(
    private val sharedPreferences: Lazy<SharedPreferences>,
) {
    /**
     * Controller type per game, falling back to the legacy
     * system+core+port choice, then the first config (the system
     * default -- DualShock for PSX). Switching pad for one early
     * PS1 game that wants Standard must not change every PS1 game.
     */
    suspend fun getControllerConfigs(
        systemId: SystemID,
        systemCoreConfig: SystemCoreConfig,
        gameKey: String? = null,
    ): Map<Int, ControllerConfig> =
        withContext(Dispatchers.IO) {
            val prefs = sharedPreferences.get()
            systemCoreConfig.controllerConfigs.entries
                .associate { (port, controllers) ->
                    val perGameName =
                        gameKey?.let {
                            prefs.getString(
                                getGameSharedPreferencesId(systemId.dbname, systemCoreConfig.coreID, port, it),
                                null,
                            )
                        }
                    val legacyName =
                        prefs.getString(
                            getSharedPreferencesId(systemId.dbname, systemCoreConfig.coreID, port),
                            null,
                        )
                    port to pickController(controllers, perGameName, legacyName)
                }
        }

    suspend fun setControllerConfig(
        systemId: SystemID,
        coreID: CoreID,
        port: Int,
        controllerName: String,
        gameKey: String?,
    ) {
        withContext(Dispatchers.IO) {
            val key =
                if (gameKey.isNullOrBlank()) {
                    getSharedPreferencesId(systemId.dbname, coreID, port)
                } else {
                    getGameSharedPreferencesId(systemId.dbname, coreID, port, gameKey)
                }
            sharedPreferences
                .get()
                .edit()
                .putString(key, controllerName)
                .apply()
        }
    }

    companion object {
        fun pickController(
            controllers: List<ControllerConfig>,
            perGameName: String?,
            legacyName: String?,
        ): ControllerConfig =
            controllers.firstOrNull { it.name == perGameName }
                ?: controllers.firstOrNull { it.name == legacyName }
                ?: controllers.first()

        fun getSharedPreferencesId(
            systemId: String,
            coreID: CoreID,
            port: Int,
        ) = "pref_key_controller_type_${systemId}_${coreID.coreName}_$port"

        fun getGameSharedPreferencesId(
            systemId: String,
            coreID: CoreID,
            port: Int,
            gameKey: String,
        ) = "${getSharedPreferencesId(systemId, coreID, port)}_game_${hashKey(gameKey)}"

        /** Stable short hash so long file URIs stay out of preference keys. */
        fun hashKey(gameKey: String): String =
            MessageDigest
                .getInstance("SHA-256")
                .digest(gameKey.toByteArray(Charsets.UTF_8))
                .joinToString("") { "%02x".format(it) }
                .take(32)
    }
}
