package com.pheremsicario.apexrgs.app.shared.settings

import android.content.Context
import com.pheremsicario.apexrgs.app.shared.library.LibraryIndexScheduler
import com.pheremsicario.apexrgs.app.shared.storage.cache.CacheCleanerWork
import com.pheremsicario.apexrgs.lib.preferences.SharedPreferencesHelper
import com.pheremsicario.apexrgs.lib.storage.DirectoriesManager

class SettingsInteractor(
    private val context: Context,
    private val directoriesManager: DirectoriesManager,
) {
    fun changeLocalStorageFolder() {
        StorageFrameworkPickerLauncher.pickFolder(context)
    }

    fun resetAllSettings() {
        SharedPreferencesHelper
            .getLegacySharedPreferences(context)
            .edit()
            .clear()
            .commit()
        SharedPreferencesHelper
            .getSharedPreferences(context)
            .edit()
            .clear()
            .commit()
        LibraryIndexScheduler.scheduleLibrarySync(context.applicationContext)
        CacheCleanerWork.enqueueCleanCacheAll(context.applicationContext)
        deleteDownloadedCores()
    }

    private fun deleteDownloadedCores() {
        directoriesManager
            .getCoresDirectory()
            .listFiles()
            ?.forEach { runCatching { it.deleteRecursively() } }
    }
}
