package com.swordfish.lemuroid.app.shared.main

import android.app.Activity
import android.app.ActivityManager
import android.app.ApplicationExitInfo
import android.content.Context
import android.content.Intent
import android.os.Build
import com.swordfish.lemuroid.R
import com.swordfish.lemuroid.app.shared.game.BaseGameActivity
import com.swordfish.lemuroid.app.shared.gamecrash.GameCrashActivity
import com.swordfish.lemuroid.app.shared.gamecrash.NativeCrashTrace
import com.swordfish.lemuroid.app.shared.savesync.SaveSyncWork
import com.swordfish.lemuroid.app.shared.storage.cache.CacheCleanerWork
import com.swordfish.lemuroid.ext.feature.review.ReviewManager
import com.swordfish.lemuroid.lib.library.db.RetrogradeDatabase
import com.swordfish.lemuroid.lib.library.db.entity.Game
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

class GameLaunchTaskHandler(
    private val reviewManager: ReviewManager,
    private val retrogradeDb: RetrogradeDatabase,
) {
    @Volatile
    private var launchTime = 0L

    fun handleGameStart(context: Context) {
        launchTime = System.currentTimeMillis()
        cancelBackgroundWork(context)
    }

    suspend fun handleGameFinish(
        enableRatingFlow: Boolean,
        activity: Activity,
        resultCode: Int,
        data: Intent?,
    ) {
        val startedAt = launchTime
        launchTime = 0L
        rescheduleBackgroundWork(activity.applicationContext)
        when (resultCode) {
            Activity.RESULT_OK -> handleSuccessfulGameFinish(activity, enableRatingFlow, data)
            Activity.RESULT_CANCELED -> reportNativeExit(activity, startedAt)
            BaseGameActivity.RESULT_ERROR ->
                handleUnsuccessfulGameFinish(
                    activity,
                    data?.getStringExtra(BaseGameActivity.PLAY_GAME_RESULT_ERROR)!!,
                    null,
                )
            BaseGameActivity.RESULT_UNEXPECTED_ERROR ->
                handleUnsuccessfulGameFinish(
                    activity,
                    activity.getString(R.string.lemuroid_crash_disclamer),
                    data?.getStringExtra(BaseGameActivity.PLAY_GAME_RESULT_ERROR),
                )
        }
    }

    private suspend fun reportNativeExit(
        activity: Activity,
        startedAt: Long,
    ) {
        if (Build.VERSION.SDK_INT < 30 || startedAt == 0L) return
        val manager = activity.getSystemService(ActivityManager::class.java) ?: return
        repeat(3) {
            val exit =
                withContext(Dispatchers.IO) {
                    runCatching {
                        manager.getHistoricalProcessExitReasons(activity.packageName, 0, 10)
                            .firstOrNull { info ->
                                info.processName == "${activity.packageName}:game" && info.timestamp >= startedAt
                            }
                    }.getOrNull()
                }
            if (exit != null) {
                val crashReasons =
                    listOf(
                        ApplicationExitInfo.REASON_CRASH_NATIVE,
                        ApplicationExitInfo.REASON_CRASH,
                        ApplicationExitInfo.REASON_LOW_MEMORY,
                        ApplicationExitInfo.REASON_ANR,
                    )
                if (exit.reason in crashReasons) {
                    val nativeDetail =
                        withContext(Dispatchers.IO) {
                            if (Build.VERSION.SDK_INT >= 31 && exit.reason == ApplicationExitInfo.REASON_CRASH_NATIVE) {
                                runCatching { exit.traceInputStream?.use(NativeCrashTrace::summarize) }.getOrNull()
                            } else {
                                null
                            }
                        }
                    val detail =
                        buildString {
                            append(
                                activity.getString(
                                    R.string.game_process_exit_detail,
                                    exit.reason,
                                    exit.status,
                                    exit.description.orEmpty(),
                                ),
                            )
                            append("\nDevice: ${Build.MANUFACTURER} ${Build.MODEL}, Android ${Build.VERSION.RELEASE}")
                            val stage = exit.processStateSummary?.toString(Charsets.UTF_8)
                            if (!stage.isNullOrBlank()) append("\nStage: $stage")
                            if (exit.reason == ApplicationExitInfo.REASON_CRASH_NATIVE) {
                                append("\n\n")
                                append(nativeDetail ?: activity.getString(R.string.game_native_trace_unavailable))
                            }
                        }
                    if (!activity.isFinishing && !activity.isDestroyed) {
                        handleUnsuccessfulGameFinish(
                            activity,
                            activity.getString(R.string.game_process_exit_message),
                            detail,
                        )
                    }
                }
                return
            }
            delay(250)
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
        GameCrashActivity.launch(activity, message, messageDetail)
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
        if (enableRatingFlow) {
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
        retrogradeDb.gameDao().markPlayed(game.id, System.currentTimeMillis())
    }
}
