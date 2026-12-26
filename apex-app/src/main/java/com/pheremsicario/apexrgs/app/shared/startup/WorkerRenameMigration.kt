package com.pheremsicario.apexrgs.app.shared.startup

import android.content.Context
import androidx.work.WorkManager
import timber.log.Timber

/**
 * Rename Phase 2 moved every worker class to a new package. WorkManager
 * persists worker class names in its database, so rows enqueued by the
 * previous build reference classes that no longer exist. Unique work names
 * are simple class names and did not change, so cancelling by unique name
 * clears the stale rows; the startup workers are re-enqueued right after
 * this runs, and the on-demand workers re-trigger on next use.
 */
object WorkerRenameMigration {
    private const val PREFS = "apex_rename_migration"
    private const val KEY_DONE = "worker_fqcn_phase2_done"

    val UNIQUE_WORK_NAMES =
        listOf(
            "CoreUpdateWork",
            "LibraryIndexWork",
            "SaveSyncWork",
            "SaveSyncWorkPeriodic",
            "CacheCleanerWork",
            "ChannelUpdateWork",
        )

    fun shouldRun(alreadyDone: Boolean): Boolean = !alreadyDone

    fun runIfNeeded(context: Context): Boolean {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        if (!shouldRun(prefs.getBoolean(KEY_DONE, false))) {
            return false
        }
        val workManager = WorkManager.getInstance(context)
        UNIQUE_WORK_NAMES.forEach { workManager.cancelUniqueWork(it) }
        prefs.edit().putBoolean(KEY_DONE, true).apply()
        Timber.i("WorkerRenameMigration: cancelled stale pre-rename unique work")
        return true
    }
}
