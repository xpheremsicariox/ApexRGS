package com.pheremsicario.apexrgs.app.utils.games

import android.content.Context
import com.pheremsicario.apexrgs.lib.library.GameSystem
import com.pheremsicario.apexrgs.lib.library.db.entity.Game

class GameUtils {
    companion object {
        fun getGameSubtitle(
            context: Context,
            game: Game,
        ): String {
            val systemName = getSystemNameForGame(context, game)
            val developerName =
                if (game.developer?.isNotBlank() == true) {
                    "- ${game.developer}"
                } else {
                    ""
                }
            return "$systemName $developerName"
        }

        private fun getSystemNameForGame(
            context: Context,
            game: Game,
        ): String {
            // Legacy rows for removed systems show their raw id instead of crashing.
            val system = GameSystem.findByIdOrNull(game.systemId) ?: return game.systemId
            return context.getString(system.shortTitleResId)
        }
    }
}
