package com.pheremsicario.apexrgs.app.shared.main

import android.app.Activity
import android.app.ActivityManager
import android.app.ApplicationExitInfo
import android.content.Context
import android.content.Intent
import android.os.Build
import com.pheremsicario.apexrgs.R
import com.pheremsicario.apexrgs.app.mobile.feature.game.Ps2MemoryCardsActivity
import com.pheremsicario.apexrgs.app.shared.game.BaseGameActivity
import com.pheremsicario.apexrgs.app.shared.gamecrash.GameCrashActivity
import com.pheremsicario.apexrgs.app.shared.gamecrash.GameExitDiagnostics
import com.pheremsicario.apexrgs.app.shared.gamecrash.NativeCrashTrace
import com.pheremsicario.apexrgs.app.shared.savesync.SaveSyncWork
import com.pheremsicario.apexrgs.app.shared.settings.LaunchCrashFlag
import com.pheremsicario.apexrgs.app.shared.storage.cache.CacheCleanerWork
import com.pheremsicario.apexrgs.ext.feature.review.ReviewManager
import com.pheremsicario.apexrgs.lib.library.SystemID
import com.pheremsicario.apexrgs.lib.library.db.ApexDatabase
import com.pheremsicario.apexrgs.lib.library.db.entity.Game
import com.pheremsicario.apexrgs.lib.preferences.SharedPreferencesHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

class GameLaunchTaskHandler(
    private val reviewManager: ReviewManager,
    private val apexDb: ApexDatabase,
) {
    @Volatile
    private var launchTime = 0L

    fun handleGameStart(context: Context) {
        launchTime = System.currentTimeMillis()
        GameExitDiagnostics.begin(context, launchTime)
        cancelBackgroundWork(context)
    }

    suspend fun handleGameFinish(
        enableRatingFlow: Boolean,
        activity: Activity,
        resultCode: Int,
        data: Intent?,
    ) {
        val startedAt = launchTime.takeIf { it > 0L } ?: GameExitDiagnostics.startedAt(activity)
        launchTime = 0L
        runCatching { rescheduleBackgroundWork(activity.applicationContext) }
        when (resultCode) {
            Activity.RESULT_OK -> {
                // Only a clean finish clears the launch flag; crash,
                // error and canceled returns leave it reading started.
                @Suppress("DEPRECATION")
                (data?.getSerializableExtra(BaseGameActivity.PLAY_GAME_RESULT_GAME) as? Game)?.let { game ->
                    LaunchCrashFlag.markCleanExit(
                        SharedPreferencesHelper.getSharedPreferences(activity.applicationContext),
                        "${game.systemId}|${game.fileUri}",
                    )
                }
                handleSuccessfulGameFinish(activity, enableRatingFlow, data)
            }
            Activity.RESULT_CANCELED -> reportNativeExit(activity, startedAt)
            BaseGameActivity.RESULT_ERROR ->
                handleUnsuccessfulGameFinish(
                    activity,
                    data?.getStringExtra(BaseGameActivity.PLAY_GAME_RESULT_ERROR)
                        ?: activity.getString(R.string.game_process_exit_message),
                    GameExitDiagnostics.detail(activity, startedAt),
                )
            BaseGameActivity.RESULT_UNEXPECTED_ERROR ->
                handleUnsuccessfulGameFinish(
                    activity,
                    activity.getString(R.string.apex_crash_disclamer),
                    listOfNotNull(
                        data?.getStringExtra(BaseGameActivity.PLAY_GAME_RESULT_ERROR),
                        GameExitDiagnostics.detail(activity, startedAt),
                    ).joinToString("\n"),
                )
        }
        GameExitDiagnostics.clearLaunch(activity)
    }

    private suspend fun reportNativeExit(
        activity: Activity,
        startedAt: Long,
    ) {
        // Android may return RESULT_CANCELED before its exit history is populated.
        // Always report unexpected returns, even when no tombstone is available.
        val fallback = GameExitDiagnostics.detail(activity, startedAt)
        var detail = fallback
        if (Build.VERSION.SDK_INT >= 30 && startedAt > 0L) {
            val manager = activity.getSystemService(ActivityManager::class.java)
            if (manager != null) {
                for (attempt in 0 until 12) {
                    val exit =
                        withContext(Dispatchers.IO) {
                            runCatching {
                                manager
                                    .getHistoricalProcessExitReasons(activity.packageName, 0, 20)
                                    .filter { info ->
                                        info.processName == "${activity.packageName}:game" &&
                                            info.timestamp >= startedAt
                                    }.maxByOrNull { it.timestamp }
                            }.getOrNull()
                        }
                    if (exit != null) {
                        val nativeDetail =
                            withContext(Dispatchers.IO) {
                                if (Build.VERSION.SDK_INT >= 31 &&
                                    (
                                        exit.reason == ApplicationExitInfo.REASON_CRASH_NATIVE ||
                                            (exit.reason == ApplicationExitInfo.REASON_SIGNALED && exit.status == 11)
                                    )
                                ) {
                                    runCatching { exit.traceInputStream?.use(NativeCrashTrace::summarize) }.getOrNull()
                                } else {
                                    null
                                }
                            }
                        detail =
                            buildString {
                                append(fallback)
                                append("\n")
                                append(
                                    activity.getString(
                                        R.string.game_process_exit_detail,
                                        exit.reason,
                                        exit.status,
                                        exit.description.orEmpty(),
                                    ),
                                )
                                val stage = exit.processStateSummary?.toString(Charsets.UTF_8)
                                if (!stage.isNullOrBlank()) append("\nAndroid stage: $stage")
                                append("\nPSS: ${exit.pss} KiB; RSS: ${exit.rss} KiB")
                                if (exit.reason == ApplicationExitInfo.REASON_CRASH_NATIVE ||
                                    (exit.reason == ApplicationExitInfo.REASON_SIGNALED && exit.status == 11)
                                ) {
                                    append("\n\n")
                                    append(nativeDetail ?: activity.getString(R.string.game_native_trace_unavailable))
                                }
                            }
                        break
                    }
                    delay(250)
                }
            }
        }
        withContext(Dispatchers.Main) {
            if (!activity.isFinishing && !activity.isDestroyed) {
                handleUnsuccessfulGameFinish(
                    activity,
                    activity.getString(R.string.game_process_exit_message),
                    detail,
                )
            }
        }
    }

    private fun cancelBackgroundWork(context: Context) {
        SaveSyncWork.cancelAutoWork(context)
        SaveSyncWork.cancelManualWork(context)
        CacheCleanerWork.cancelCleanCacheLRU(context)
    }

    private fun rescheduleBackgroundWork(context: Context) {
        // Let's slightly delay the sync. Maybe the user wants to play another game.
        SaveSyncWork.enqueueAutoWork(context, 5)
        CacheCleanerWork.enqueueCleanCacheLRU(context)
    }

    private fun handleUnsuccessfulGameFinish(
        activity: Activity,
        message: String,
        messageDetail: String?,
    ) {
        activity.runOnUiThread {
            if (!activity.isFinishing && !activity.isDestroyed) {
                GameCrashActivity.launch(activity, message, messageDetail)
            }
        }
    }

    private suspend fun handleSuccessfulGameFinish(
        activity: Activity,
        enableRatingFlow: Boolean,
        data: Intent?,
    ) {
        val duration =
            data?.extras?.getLong(BaseGameActivity.PLAY_GAME_RESULT_SESSION_DURATION)
                ?: 0L
        val game = data?.extras?.getSerializable(BaseGameActivity.PLAY_GAME_RESULT_GAME) as Game

        updateGamePlayedTimestamp(game)
        val openCards = data?.getBooleanExtra(BaseGameActivity.PLAY_GAME_RESULT_PS2_CARDS, false) == true
        if (openCards && game.systemId == SystemID.PS2_DISC.dbname) {
            withContext(Dispatchers.Main) {
                if (!activity.isFinishing && !activity.isDestroyed) {
                    activity.startActivity(Intent(activity, Ps2MemoryCardsActivity::class.java))
                }
            }
        } else if (enableRatingFlow) {
            displayReviewRequest(activity, duration)
        }
    }

    private suspend fun displayReviewRequest(
        activity: Activity,
        durationMillis: Long,
    ) {
        delay(500)
        reviewManager.launchReviewFlow(activity, durationMillis)
    }

    private suspend fun updateGamePlayedTimestamp(game: Game) {
        apexDb.gameDao().markPlayed(game.id, System.currentTimeMillis())
    }
}
