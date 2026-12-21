package com.swordfish.lemuroid.lib.game

class GameLoaderException(val error: GameLoaderError, cause: Throwable? = null) : RuntimeException(
    "Game Loader error: $error",
    cause,
)

sealed class GameLoaderError {
    object GLIncompatible : GameLoaderError()

    object Generic : GameLoaderError()

    object LoadCore : GameLoaderError()

    object LoadGame : GameLoaderError()

    object Saves : GameLoaderError()

    object AutoState : GameLoaderError()

    object Ps3Hardware : GameLoaderError()

    object Ps3FirmwareMissing : GameLoaderError()

    object InsufficientSpace : GameLoaderError()

    object UnsupportedArchitecture : GameLoaderError()

    data class MissingBiosFiles(val missingFiles: List<String>) : GameLoaderError()
}
