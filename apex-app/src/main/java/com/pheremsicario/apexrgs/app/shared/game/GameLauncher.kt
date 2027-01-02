package com.pheremsicario.apexrgs.app.shared.game

import android.app.Activity
import android.app.ActivityManager
import com.pheremsicario.apexrgs.R
import com.pheremsicario.apexrgs.app.mobile.feature.game.GameActivity
import com.pheremsicario.apexrgs.app.mobile.feature.gamemenu.GameMenuActivity
import com.pheremsicario.apexrgs.app.shared.main.GameLaunchTaskHandler
import com.pheremsicario.apexrgs.app.shared.settings.AutoTuningStore
import com.pheremsicario.apexrgs.app.shared.settings.LaunchCrashFlag
import com.pheremsicario.apexrgs.app.tv.game.TVGameActivity
import com.pheremsicario.apexrgs.app.tv.gamemenu.TVGameMenuActivity
import com.pheremsicario.apexrgs.common.displayToast
import com.pheremsicario.apexrgs.lib.library.GameSystem
import com.pheremsicario.apexrgs.lib.library.SystemID
import com.pheremsicario.apexrgs.lib.library.db.entity.Game
import com.pheremsicario.apexrgs.lib.preferences.SharedPreferencesHelper
import kotlinx.coroutines.DelicateCoroutinesApi
import kotlinx.coroutines.GlobalScope
import kotlinx.coroutines.launch

class GameLauncher(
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

        // A shortcut can outlive a system's entry in the library.
        val system = GameSystem.findByIdOrNull(game.systemId)
        if (system == null) {
            activity.displayToast(R.string.game_loader_error_load_game)
            return false
        }

        GlobalScope.launch {
            val coreConfig = system.systemCoreConfigs.single()
            val prefs = SharedPreferencesHelper.getSharedPreferences(activity.applicationContext)
            val gameKey = "${game.systemId}|${game.fileUri}"
            // Before marking started: a tuning trial armed in a launch
            // that crashed is reverted here, so this launch runs the
            // restored rows; a trial written last session arms now.
            if (game.systemId == SystemID.PS2_DISC.dbname) {
                AutoTuningStore.onLaunch(
                    prefs,
                    gameKey,
                    LaunchCrashFlag.lastLaunchCrashed(prefs, gameKey),
                )
            }
            // Committed synchronously: if the game process crashes,
            // this flag is what the sheet reads next time.
            LaunchCrashFlag.markStarted(prefs, gameKey)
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
