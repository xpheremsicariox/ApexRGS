package com.pheremsicario.apexrgs.app.shared.library

import android.content.Context
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager

object LibraryIndexScheduler {
    val CORE_UPDATE_WORK_ID: String = CoreUpdateWork::class.java.simpleName
    val LIBRARY_INDEX_WORK_ID: String = LibraryIndexWork::class.java.simpleName

    /** Where the last scan report text is kept for Settings. */
    const val REPORT_PREFS = "library_maintenance"
    const val REPORT_KEY = "last_scan_report"
    const val REPORT_TIME_KEY = "last_scan_report_time"

    private const val AUTO_SYNC_MIN_INTERVAL_MS = 10 * 60 * 1000L

    @Volatile
    private var lastSyncScheduledAtMs = 0L

    fun scheduleLibrarySync(applicationContext: Context) {
        lastSyncScheduledAtMs = System.currentTimeMillis()
        WorkManager.getInstance(applicationContext)
            .beginUniqueWork(
                LIBRARY_INDEX_WORK_ID,
                ExistingWorkPolicy.APPEND_OR_REPLACE,
                OneTimeWorkRequestBuilder<LibraryIndexWork>().build(),
            )
            .enqueue()
    }

    /**
     * Automatic cleanup when the library opens / app returns to foreground
     * (e.g. after deleting files in the file manager), throttled so
     * flipping apps does not rescan constantly. The scan itself only
     * removes entries proven missing; inaccessible folders keep theirs.
     */
    fun scheduleLibrarySyncThrottled(applicationContext: Context) {
        val now = System.currentTimeMillis()
        if (now - lastSyncScheduledAtMs < AUTO_SYNC_MIN_INTERVAL_MS) return
        scheduleLibrarySync(applicationContext)
    }

    fun scheduleCoreUpdate(applicationContext: Context) {
        WorkManager.getInstance(applicationContext)
            .beginUniqueWork(
                CORE_UPDATE_WORK_ID,
                ExistingWorkPolicy.APPEND_OR_REPLACE,
                OneTimeWorkRequestBuilder<CoreUpdateWork>().build(),
            )
            .enqueue()
    }

    fun cancelLibrarySync(applicationContext: Context) {
        WorkManager.getInstance(applicationContext).cancelUniqueWork(LIBRARY_INDEX_WORK_ID)
    }

    fun cancelCoreUpdate(applicationContext: Context) {
        WorkManager.getInstance(applicationContext).cancelUniqueWork(CORE_UPDATE_WORK_ID)
    }
}
