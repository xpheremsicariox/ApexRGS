package com.pheremsicario.apexrgs.lib.storage.cache

import android.content.Context
import android.os.Environment
import android.os.StatFs
import android.text.format.Formatter
import com.pheremsicario.apexrgs.common.kotlin.gigaBytes
import com.pheremsicario.apexrgs.common.kotlin.megaBytes
import com.pheremsicario.apexrgs.lib.storage.local.LocalStorageProvider
import com.pheremsicario.apexrgs.lib.storage.local.StorageAccessFrameworkProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import timber.log.Timber
import java.io.File
import kotlin.math.abs
import kotlin.math.roundToLong

object CacheCleaner {
    private val MIN_CACHE_LIMIT = 64L.megaBytes()
    private val MAX_CACHE_LIMIT = 10L.gigaBytes()

    fun getSupportedCacheLimits(): List<Long> {
        return generateSequence(MIN_CACHE_LIMIT) { it * 2L }
            .takeWhile { it <= MAX_CACHE_LIMIT }
            .toList()
    }

    fun getDefaultCacheLimit(): Long {
        val defaultCacheSize = (getInternalMemorySize() * 0.01f).roundToLong()
        return getClosestCacheLimit(defaultCacheSize)
    }

    private fun getClosestCacheLimit(size: Long): Long {
        return getSupportedCacheLimits()
            .minByOrNull { abs(it - size) } ?: 0
    }

    private fun getInternalMemorySize(): Long {
        val path: File = Environment.getDataDirectory()
        val stat = StatFs(path.absolutePath)
        return stat.blockSizeLong * stat.blockCountLong
    }

    suspend fun cleanAll(appContext: Context): Unit =
        withContext(Dispatchers.IO) {
            Timber.i("Running cache cleanup everything task")
            appContext.cacheDir.listFiles()?.forEach { it.deleteRecursively() }
        }

    suspend fun clean(
        appContext: Context,
        requestedLimit: Long,
    ): Unit =
        withContext(Dispatchers.IO) {
            Timber.i("Running cache cleanup lru task")
            val cacheLimit = getClosestCacheLimit(requestedLimit)

            val cacheFoldersSequence =
                sequenceOf(
                    File(appContext.cacheDir, StorageAccessFrameworkProvider.SAF_CACHE_SUBFOLDER).walkBottomUp(),
                    File(appContext.cacheDir, LocalStorageProvider.LOCAL_STORAGE_CACHE_SUBFOLDER).walkBottomUp(),
                )

            val remaining = trimGameCache(cacheFoldersSequence.flatten(), cacheLimit)
            Timber.i(
                "Game cache after cleanup: ${printSize(appContext, remaining)} / ${printSize(appContext, cacheLimit)}",
            )
        }

    private fun printSize(
        appContext: Context,
        size: Long,
    ): String {
        return Formatter.formatFileSize(appContext, size)
    }
}

private data class CachedFile(val file: File, val size: Long, val lastUsed: Long)

internal suspend fun trimGameCache(
    files: Sequence<File>,
    limit: Long,
    now: Long = System.currentTimeMillis(),
): Long {
    val context = currentCoroutineContext()
    val entries = mutableListOf<CachedFile>()
    var total = 0L
    for (file in files) {
        context.ensureActive()
        if (!file.isFile) continue
        val lastUsed = file.lastModified()
        if (file.name.startsWith(".rom-") && file.name.endsWith(".part")) {
            // A process killed during extraction can leave a temporary file behind.
            if (now - lastUsed > 24L * 60 * 60 * 1000) file.delete()
            continue
        }
        val size = file.length()
        entries.add(CachedFile(file, size, lastUsed))
        total += size
    }

    if (total <= limit) return total
    // Sort the snapshot without querying the filesystem for each comparison.
    entries.sortBy { it.lastUsed }
    for ((file, size, lastUsed) in entries) {
        context.ensureActive()
        if (total <= limit) break
        // A launch can refresh a file while this background job is winding down.
        if (file.lastModified() != lastUsed) continue
        if (file.delete()) {
            total -= size
            file.parentFile?.delete() // Only succeeds for an empty directory.
        }
    }
    return total
}
