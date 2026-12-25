package com.swordfish.lemuroid.app.shared.library

import android.app.NotificationManager
import android.content.Context
import android.widget.Toast
import androidx.work.CoroutineWorker
import androidx.work.ListenableWorker
import androidx.work.WorkerParameters
import com.swordfish.lemuroid.R
import com.swordfish.lemuroid.app.mobile.shared.NotificationsManager
import com.swordfish.lemuroid.app.utils.android.createSyncForegroundInfo
import com.swordfish.lemuroid.lib.injection.AndroidWorkerInjection
import com.swordfish.lemuroid.lib.injection.WorkerKey
import com.swordfish.lemuroid.lib.library.LemuroidLibrary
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
    lateinit var lemuroidLibrary: LemuroidLibrary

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
            val cleanup = withContext(Dispatchers.IO) { lemuroidLibrary.indexLibrary() }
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
                if (cleanup.incompleteProviderIds.isNotEmpty() || cleanup.keptMissingCount > 0) {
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
            withContext(Dispatchers.Main) {
                Toast.makeText(applicationContext, R.string.library_scan_failed, Toast.LENGTH_LONG).show()
            }
            return Result.failure()
        }

        LibraryIndexScheduler.scheduleCoreUpdate(applicationContext)

        return Result.success()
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
