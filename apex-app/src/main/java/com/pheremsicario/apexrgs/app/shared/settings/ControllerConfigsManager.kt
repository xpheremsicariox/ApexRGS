package com.pheremsicario.apexrgs.app.shared.settings

import android.content.SharedPreferences
import com.pheremsicario.apexrgs.lib.controller.ControllerConfig
import com.pheremsicario.apexrgs.lib.controller.ControllerTypePrefs
import com.pheremsicario.apexrgs.lib.library.CoreID
import com.pheremsicario.apexrgs.lib.library.SystemCoreConfig
import com.pheremsicario.apexrgs.lib.library.SystemID
import dagger.Lazy
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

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
                .commit()
        }
    }

    companion object {
        fun pickController(
            controllers: List<ControllerConfig>,
            perGameName: String?,
            legacyName: String?,
        ): ControllerConfig {
            val name =
                ControllerTypePrefs.pickName(
                    controllers.map { it.name },
                    perGameName,
                    legacyName,
                )
            return controllers.firstOrNull { it.name == name } ?: controllers.first()
        }

        // Key format lives in ControllerTypePrefs (shared library)
        // so core-variable loading resolves the identical per-game
        // pad selection for the PCSX pad-type injection.
        fun getSharedPreferencesId(
            systemId: String,
            coreID: CoreID,
            port: Int,
        ) = ControllerTypePrefs.sharedPreferencesId(systemId, coreID.coreName, port)

        fun getGameSharedPreferencesId(
            systemId: String,
            coreID: CoreID,
            port: Int,
            gameKey: String,
        ) = ControllerTypePrefs.gameSharedPreferencesId(systemId, coreID.coreName, port, gameKey)

        /** Stable short hash so long file URIs stay out of preference keys. */
        fun hashKey(gameKey: String): String = ControllerTypePrefs.hashKey(gameKey)
    }
}
