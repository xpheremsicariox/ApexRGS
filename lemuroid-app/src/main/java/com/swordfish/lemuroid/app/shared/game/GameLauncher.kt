package com.swordfish.lemuroid.app.shared.game

import android.app.Activity
import android.app.ActivityManager
import com.swordfish.lemuroid.R
import com.swordfish.lemuroid.app.mobile.feature.game.GameActivity
import com.swordfish.lemuroid.app.mobile.feature.gamemenu.GameMenuActivity
import com.swordfish.lemuroid.app.shared.main.GameLaunchTaskHandler
import com.swordfish.lemuroid.app.tv.game.TVGameActivity
import com.swordfish.lemuroid.app.tv.gamemenu.TVGameMenuActivity
import com.swordfish.lemuroid.common.coroutines.safeLaunch
import com.swordfish.lemuroid.common.displayToast
import com.swordfish.lemuroid.lib.core.CoresSelection
import com.swordfish.lemuroid.lib.library.GameSystem
import com.swordfish.lemuroid.lib.library.db.entity.Game
import kotlinx.coroutines.DelicateCoroutinesApi
import kotlinx.coroutines.GlobalScope
import kotlinx.coroutines.launch

class GameLauncher(
    private val coresSelection: CoresSelection,
    private val gameLaunchTaskHandler: GameLaunchTaskHandler,
) {
    @OptIn(DelicateCoroutinesApi::class)
    fun launchGameAsync(
        activity: Activity,
        game: Game,
        loadSave: Boolean,
        leanback: Boolean,
    ): Boolean {
        if (GameProcessLock.isHeldByAnotherProcess(activity.applicationContext)) {
            // A running game can be in another task, even when its notification is hidden.
            if (!bringRunningGameToFront(activity)) {
                activity.displayToast(R.string.game_process_another_game_running)
            }
            return false
        }

        val system = GameSystem.findById(game.systemId)
        if (system.usesExternalEmulator) {
            val launched = PlayStationLauncher.launch(activity, system.id, game.fileUri)
            if (launched) GlobalScope.safeLaunch { gameLaunchTaskHandler.updateGamePlayedTimestamp(game) }
            return launched
        }

        GlobalScope.launch {
            val coreConfig = coresSelection.getCoreConfigForSystem(system)
            gameLaunchTaskHandler.handleGameStart(activity.applicationContext)
            BaseGameActivity.launchGame(activity, coreConfig, game, loadSave, leanback)
        }

        return true
    }

    private fun bringRunningGameToFront(activity: Activity): Boolean {
        val gameScreens =
            setOf(
                GameActivity::class.java.name,
                GameMenuActivity::class.java.name,
                TVGameActivity::class.java.name,
                TVGameMenuActivity::class.java.name,
            )
        return try {
            val manager = activity.getSystemService(ActivityManager::class.java) ?: return false
            val task = manager.appTasks.firstOrNull { it.taskInfo.topActivity?.className in gameScreens }
            task?.moveToFront()
            task != null
        } catch (_: RuntimeException) {
            // The task may have finished while the game service is flushing its save queue.
            false
        }
    }
}
