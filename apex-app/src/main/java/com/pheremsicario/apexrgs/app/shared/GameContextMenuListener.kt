package com.pheremsicario.apexrgs.app.shared

import android.view.ContextMenu
import android.view.View
import com.pheremsicario.apexrgs.R
import com.pheremsicario.apexrgs.lib.library.GameSystem
import com.pheremsicario.apexrgs.lib.library.db.entity.Game

class GameContextMenuListener(
    private val gameInteractor: GameInteractor,
    private val game: Game,
) : View.OnCreateContextMenuListener {
    override fun onCreateContextMenu(
        menu: ContextMenu,
        v: View,
        menuInfo: ContextMenu.ContextMenuInfo?,
    ) {
        // Legacy rows for removed systems keep favorite/shortcut actions, no launch.
        val system = GameSystem.findByIdOrNull(game.systemId)
        val coreManagedSaves = system?.managesOwnSaves ?: false
        if (system != null) {
            val playLabel = if (coreManagedSaves) R.string.hub_play else R.string.game_context_menu_resume
            menu.add(playLabel).setOnMenuItemClickListener {
                gameInteractor.onGamePlay(game)
                true
            }
        }

        if (system != null && !coreManagedSaves) {
            menu.add(R.string.game_context_menu_restart).setOnMenuItemClickListener {
                gameInteractor.onGameRestart(game)
                true
            }
        }

        if (game.isFavorite) {
            menu.add(R.string.game_context_menu_remove_from_favorites).setOnMenuItemClickListener {
                gameInteractor.onFavoriteToggle(game, false)
                true
            }
        } else {
            menu.add(R.string.game_context_menu_add_to_favorites).setOnMenuItemClickListener {
                gameInteractor.onFavoriteToggle(game, true)
                true
            }
        }

        if (gameInteractor.supportShortcuts()) {
            menu.add(R.string.game_context_menu_create_shortcut).setOnMenuItemClickListener {
                gameInteractor.onCreateShortcut(game)
                true
            }
        }
    }
}
