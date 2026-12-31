package com.pheremsicario.apexrgs.app.shared.library

import android.app.NotificationManager
import android.content.Context
import android.widget.Toast
import androidx.work.CoroutineWorker
import androidx.work.ListenableWorker
import androidx.work.WorkerParameters
import com.pheremsicario.apexrgs.R
import com.pheremsicario.apexrgs.app.mobile.shared.NotificationsManager
import com.pheremsicario.apexrgs.app.utils.android.createSyncForegroundInfo
import com.pheremsicario.apexrgs.lib.injection.AndroidWorkerInjection
import com.pheremsicario.apexrgs.lib.injection.WorkerKey
import com.pheremsicario.apexrgs.lib.library.ApexLibrary
import com.pheremsicario.apexrgs.lib.library.LibraryCleanupResult
import com.pheremsicario.apexrgs.lib.library.MissingKeepReason
import dagger.Binds
import dagger.android.AndroidInjector
import dagger.multibindings.IntoMap
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import timber.log.Timber
import javax.inject.Inject

class LibraryIndexWork(
    context: Context,
    workerParams: WorkerParameters,
) : CoroutineWorker(context, workerParams) {
    @Inject
    lateinit var apexLibrary: ApexLibrary

    override suspend fun doWork(): Result {
        AndroidWorkerInjection.inject(this)

        val notificationsManager = NotificationsManager(applicationContext)

        val foregroundInfo =
            createSyncForegroundInfo(
                NotificationsManager.LIBRARY_INDEXING_NOTIFICATION_ID,
                notificationsManager.libraryIndexingNotification(),
            )

        setForegroundAsync(foregroundInfo)

        try {
            val cleanup = withContext(Dispatchers.IO) { apexLibrary.indexLibrary() }
            // Always keep the full report for Settings > Last scan report,
            // so a kept ghost entry shows exactly which guard kept it
            // instead of a vague toast.
            saveScanReport(buildScanReport(cleanup))
            if (cleanup.hasNotice) {
                val lines = mutableListOf<String>()
                if (cleanup.removedGameNames.isNotEmpty()) {
                    lines.add(
                        applicationContext.getString(
                            R.string.library_cleanup_removed,
                            cleanup.removedGameNames.size,
                            cleanup.removedGameNames.joinToString(", "),
                        ),
                    )
                }
                if (cleanup.orphanLinkedFileNames.isNotEmpty()) {
                    lines.add(
                        applicationContext.getString(
                            R.string.library_cleanup_orphan_linked,
                            cleanup.orphanLinkedFileNames.joinToString(", "),
                        ),
                    )
                }
                if (cleanup.keptMissingCount > 0) {
                    lines.add(keptSummary(cleanup))
                } else if (cleanup.incompleteProviderIds.isNotEmpty()) {
                    lines.add(applicationContext.getString(R.string.library_cleanup_incomplete))
                }
                val message = lines.joinToString("\n\n")
                val notificationManager =
                    applicationContext.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
                notificationManager?.notify(
                    NotificationsManager.LIBRARY_CLEANUP_NOTIFICATION_ID,
                    notificationsManager.libraryCleanupNotification(message),
                )
                withContext(Dispatchers.Main) {
                    Toast.makeText(applicationContext, message, Toast.LENGTH_LONG).show()
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Timber.e(e, "Library scan failed")
            saveScanReport(
                applicationContext.getString(
                    R.string.library_scan_report_failed,
                    e.message ?: e.javaClass.simpleName,
                ),
            )
            withContext(Dispatchers.Main) {
                Toast.makeText(applicationContext, R.string.library_scan_failed, Toast.LENGTH_LONG).show()
            }
            return Result.failure()
        }

        LibraryIndexScheduler.scheduleCoreUpdate(applicationContext)

        return Result.success()
    }

    private fun saveScanReport(report: String) {
        applicationContext
            .getSharedPreferences(LibraryIndexScheduler.REPORT_PREFS, Context.MODE_PRIVATE)
            .edit()
            .putString(LibraryIndexScheduler.REPORT_KEY, report)
            .putLong(LibraryIndexScheduler.REPORT_TIME_KEY, System.currentTimeMillis())
            .apply()
    }

    private fun keptReasonLabel(reason: MissingKeepReason): String =
        applicationContext.getString(
            when (reason) {
                MissingKeepReason.FOLDER_INACCESSIBLE -> R.string.library_kept_folder_inaccessible
                MissingKeepReason.LISTING_INCOMPLETE -> R.string.library_kept_listing_incomplete
                MissingKeepReason.FILE_STILL_EXISTS -> R.string.library_kept_file_exists
            },
        )

    private fun keptSummary(cleanup: LibraryCleanupResult): String {
        val reasons =
            cleanup.keptReasons.entries.joinToString("\n") { (reason, count) ->
                "• $count × ${keptReasonLabel(reason)}"
            }
        return applicationContext.getString(R.string.library_cleanup_kept, cleanup.keptMissingCount) +
            if (reasons.isEmpty()) "" else "\n$reasons"
    }

    private fun buildScanReport(cleanup: LibraryCleanupResult): String {
        val lines = mutableListOf<String>()
        for (report in cleanup.providerReports) {
            val folder =
                when (report.providerId) {
                    "access_framework" ->
                        applicationContext.getString(R.string.library_scan_folder_selected)
                    "local" -> applicationContext.getString(R.string.library_scan_folder_internal)
                    else -> report.providerId
                }
            lines.add(
                when {
                    !report.configured ->
                        applicationContext.getString(R.string.library_scan_folder_not_selected, folder)
                    report.completed ->
                        applicationContext.getString(
                            R.string.library_scan_folder_done,
                            folder,
                            report.filesFound,
                        )
                    else ->
                        applicationContext.getString(
                            R.string.library_scan_folder_incomplete,
                            folder,
                            report.filesFound,
                            report.error ?: applicationContext.getString(R.string.library_scan_unknown_error),
                        )
                },
            )
        }
        lines.add(
            applicationContext.getString(
                R.string.library_scan_counts,
                cleanup.entriesChecked,
                cleanup.filesFound,
                cleanup.missingFound,
                cleanup.removedGameNames.size,
                cleanup.keptMissingCount,
            ),
        )
        if (cleanup.duplicateCards > 0) {
            lines.add(
                applicationContext.getString(
                    R.string.library_scan_duplicates,
                    cleanup.duplicateCards,
                    cleanup.groupedSelectedEntries,
                    cleanup.groupedLocalEntries,
                ),
            )
        }
        if (cleanup.removedGameNames.isNotEmpty()) {
            lines.add(
                applicationContext.getString(
                    R.string.library_cleanup_removed,
                    cleanup.removedGameNames.size,
                    cleanup.removedGameNames.joinToString(", "),
                ),
            )
        }
        if (cleanup.keptMissingCount > 0) {
            lines.add(keptSummary(cleanup))
            lines.add(applicationContext.getString(R.string.library_scan_kept_hint))
        }
        if (cleanup.orphanLinkedFileNames.isNotEmpty()) {
            lines.add(
                applicationContext.getString(
                    R.string.library_cleanup_orphan_linked,
                    cleanup.orphanLinkedFileNames.joinToString(", "),
                ),
            )
        }
        if (cleanup.brokenManifests.isNotEmpty()) {
            lines.add(
                applicationContext.getString(
                    R.string.library_scan_broken_manifests,
                    cleanup.brokenManifests.joinToString("\n") { "• $it" },
                ),
            )
        }
        if (cleanup.unsupportedDiscFiles.isNotEmpty()) {
            lines.add(
                applicationContext.getString(
                    R.string.library_scan_unsupported_discs,
                    cleanup.unsupportedDiscFiles.joinToString("\n") { "• $it" },
                ),
            )
        }
        if (cleanup.identificationErrors > 0) {
            lines.add(
                applicationContext.getString(
                    R.string.library_scan_identify_errors,
                    cleanup.identificationErrors,
                ),
            )
            if (cleanup.identificationIssues.isNotEmpty()) {
                lines.add(cleanup.identificationIssues.joinToString("\n") { "• $it" })
            }
        }
        return lines.joinToString("\n\n")
    }

    @dagger.Module(subcomponents = [Subcomponent::class])
    abstract class Module {
        @Binds
        @IntoMap
        @WorkerKey(LibraryIndexWork::class)
        abstract fun bindMyWorkerFactory(builder: Subcomponent.Builder): AndroidInjector.Factory<out ListenableWorker>
    }

    @dagger.Subcomponent
    interface Subcomponent : AndroidInjector<LibraryIndexWork> {
        @dagger.Subcomponent.Builder
        abstract class Builder : AndroidInjector.Builder<LibraryIndexWork>()
    }
}
