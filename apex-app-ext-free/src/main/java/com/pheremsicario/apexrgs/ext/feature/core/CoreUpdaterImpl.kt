/*
 * CoreManager.kt
 *
 * Copyright (C) 2017 Retrograde Project
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program.  If not, see <http://www.gnu.org/licenses/>.
 */

package com.pheremsicario.apexrgs.ext.feature.core

import android.content.Context
import android.content.SharedPreferences
import android.net.Uri
import android.os.Build
import android.os.Process
import com.pheremsicario.apexrgs.common.files.safeDelete
import com.pheremsicario.apexrgs.common.kotlin.writeToFile
import com.pheremsicario.apexrgs.lib.core.CoreUpdater
import com.pheremsicario.apexrgs.lib.library.CoreID
import com.pheremsicario.apexrgs.lib.preferences.SharedPreferencesHelper
import com.pheremsicario.apexrgs.lib.storage.DirectoriesManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.asFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.withContext
import retrofit2.Retrofit
import timber.log.Timber
import java.io.File
import java.io.IOException
import java.io.RandomAccessFile

class CoreUpdaterImpl(
    private val directoriesManager: DirectoriesManager,
    retrofit: Retrofit,
) : CoreUpdater {
    // This is the last tagged versions of cores.
    companion object {
        private const val CORES_VERSION = "1.17.0"
    }

    private val baseUri = Uri.parse("https://github.com/Swordfish90/LemuroidCores/")

    private val api = retrofit.create(CoreUpdater.CoreManagerApi::class.java)

    override suspend fun downloadCores(
        context: Context,
        coreIDs: List<CoreID>,
    ) {
        val sharedPreferences = SharedPreferencesHelper.getSharedPreferences(context.applicationContext)
        coreIDs.asFlow()
            .onEach { retrieveAssets(it, sharedPreferences) }
            .onEach { retrieveFile(context, it) }
            .collect()
    }

    private suspend fun retrieveFile(
        context: Context,
        coreID: CoreID,
    ) {
        findBundledLibrary(context, coreID) ?: downloadCoreFromGithub(coreID)
    }

    private suspend fun retrieveAssets(
        coreID: CoreID,
        sharedPreferences: SharedPreferences,
    ) {
        CoreID.getAssetManager(coreID)
            .retrieveAssetsIfNeeded(api, directoriesManager, sharedPreferences)
    }

    private suspend fun downloadCoreFromGithub(coreID: CoreID): File {
        Timber.i("Downloading core $coreID from github")

        val mainCoresDirectory = directoriesManager.getCoresDirectory()
        val abi = processAbi()
        val coresDirectory =
            File(mainCoresDirectory, "$CORES_VERSION/$abi").apply {
                mkdirs()
            }

        val libFileName = coreID.libretroFileName
        val destFile = File(coresDirectory, libFileName)

        if (validNativeLibrary(destFile, abi)) return destFile

        val uri =
            baseUri.buildUpon()
                .appendEncodedPath("raw/$CORES_VERSION/lemuroid_core_${coreID.coreName}/src/main/jniLibs/")
                .appendPath(abi)
                .appendPath(libFileName)
                .build()

        val temporary = File.createTempFile(".core-", ".part", coresDirectory)
        try {
            downloadFile(uri, temporary)
            if (!validNativeLibrary(temporary, abi)) throw IOException("Invalid native core for $abi")
            if (!temporary.renameTo(destFile)) throw IOException("Cannot install downloaded core")
            return destFile
        } finally {
            temporary.safeDelete()
        }
    }

    private suspend fun downloadFile(
        uri: Uri,
        destFile: File,
    ) {
        val response = api.downloadFile(uri.toString())

        if (!response.isSuccessful) {
            Timber.e("Download core response was unsuccessful")
            throw Exception(response.errorBody()?.string() ?: "Download error")
        }

        val body = response.body() ?: throw IOException("Empty core download")
        body.use { it.writeToFile(destFile) }
    }

    private suspend fun findBundledLibrary(
        context: Context,
        coreID: CoreID,
    ): File? =
        withContext(Dispatchers.IO) {
            File(context.applicationInfo.nativeLibraryDir)
                .walkBottomUp()
                .firstOrNull { it.isFile && it.name == coreID.libretroFileName }
        }

    private fun processAbi(): String {
        val abis = if (Process.is64Bit()) Build.SUPPORTED_64_BIT_ABIS else Build.SUPPORTED_32_BIT_ABIS
        return abis.firstOrNull() ?: throw IOException("No supported native ABI")
    }

    private fun validNativeLibrary(
        file: File,
        abi: String,
    ): Boolean =
        runCatching {
            val expected =
                when (abi) {
                    "arm64-v8a" -> 2 to 183
                    "armeabi-v7a" -> 1 to 40
                    "x86_64" -> 2 to 62
                    "x86" -> 1 to 3
                    else -> return false
                }
            if (!file.isFile || file.length() < 64) return false
            RandomAccessFile(file, "r").use { input ->
                val header = ByteArray(20)
                input.readFully(header)
                val magic = byteArrayOf(0x7f, 0x45, 0x4c, 0x46)
                val machine = (header[18].toInt() and 255) or ((header[19].toInt() and 255) shl 8)
                header.copyOfRange(0, 4).contentEquals(magic) &&
                    header[4].toInt() == expected.first && header[5].toInt() == 1 &&
                    header[16].toInt() == 3 && header[17].toInt() == 0 && machine == expected.second
            }
        }.getOrDefault(false)
}
