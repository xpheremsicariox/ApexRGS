package com.pheremsicario.apexrgs.lib.storage.local

import android.content.Context
import com.pheremsicario.apexrgs.common.kotlin.calculateCrc32
import com.pheremsicario.apexrgs.common.kotlin.toStringCRC32
import com.pheremsicario.apexrgs.lib.storage.BaseStorageFile
import com.pheremsicario.apexrgs.lib.storage.StorageFile
import com.pheremsicario.apexrgs.lib.storage.scanner.SerialScanner
import timber.log.Timber
import java.io.IOException
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream

object DocumentFileParser {
    private const val MAX_CHECKED_ENTRIES = 3
    private const val SINGLE_ARCHIVE_THRESHOLD = 0.9
    private const val MAX_SIZE_CRC32 = 1_000_000_000

    fun parseDocumentFile(
        context: Context,
        baseStorageFile: BaseStorageFile,
    ): StorageFile {
        if (baseStorageFile.extension.equals("7z", ignoreCase = true)) {
            return parseSevenZip(context, baseStorageFile)
        }
        return if (baseStorageFile.extension.equals("zip", ignoreCase = true)) {
            Timber.d("Detected zip file. ${baseStorageFile.name}")
            parseZipFile(context, baseStorageFile)
        } else {
            Timber.d("Detected standard file. ${baseStorageFile.name}")
            parseStandardFile(context, baseStorageFile)
        }
    }

    private fun parseSevenZip(
        context: Context,
        file: BaseStorageFile,
    ): StorageFile {
        val input = context.contentResolver.openInputStream(file.uri) ?: throw IOException("Cannot open archive")
        return SevenZipArchive.withArchive(context.cacheDir, input) { archive ->
            val entries = archive.entries.filter { !it.isDirectory && it.hasStream() }
            val entry = entries.singleOrNull() ?: throw IOException("Only single-game 7z archives are supported")
            StorageFile(
                entry.name,
                entry.size,
                if (entry.hasCrc) entry.crcValue.toStringCRC32() else null,
                null,
                file.uri,
                file.path,
                null,
            )
        }
    }

    private fun parseZipFile(
        context: Context,
        baseStorageFile: BaseStorageFile,
    ): StorageFile {
        val inputStream =
            context.contentResolver.openInputStream(baseStorageFile.uri) ?: throw IOException("Cannot open archive")
        return ZipInputStream(inputStream.buffered(64 * 1024)).use {
            val gameEntry = findGameEntry(it, baseStorageFile.size)
            if (gameEntry != null) {
                Timber.d("Handing zip file as compressed game: ${baseStorageFile.name}")
                parseCompressedGame(baseStorageFile, gameEntry, it)
            } else {
                Timber.d("Handing zip file as standard: ${baseStorageFile.name}")
                parseStandardFile(context, baseStorageFile)
            }
        }
    }

    private fun parseCompressedGame(
        baseStorageFile: BaseStorageFile,
        entry: ZipEntry,
        zipInputStream: ZipInputStream,
    ): StorageFile {
        Timber.d("Processing zipped entry: ${entry.name}")

        val diskInfo = SerialScanner.extractInfo(entry.name) { zipInputStream }

        return StorageFile(
            entry.name,
            entry.size,
            entry.crc.toStringCRC32(),
            diskInfo.serial,
            baseStorageFile.uri,
            baseStorageFile.uri.path,
            diskInfo.systemID,
            unsupported = diskInfo.unsupported,
        )
    }

    private fun parseStandardFile(
        context: Context,
        baseStorageFile: BaseStorageFile,
    ): StorageFile {
        val diskInfo =
            SerialScanner.extractInfo(baseStorageFile.name) {
                context.contentResolver.openInputStream(baseStorageFile.uri)
            }

        val crc32 =
            if (!diskInfo.unsupported && baseStorageFile.size < MAX_SIZE_CRC32 && diskInfo.serial == null) {
                context.contentResolver.openInputStream(baseStorageFile.uri)?.calculateCrc32()
            } else {
                null
            }

        Timber.d("Parsed standard file: $baseStorageFile")

        return StorageFile(
            baseStorageFile.name,
            baseStorageFile.size,
            crc32,
            diskInfo.serial,
            baseStorageFile.uri,
            baseStorageFile.uri.path,
            diskInfo.systemID,
            unsupported = diskInfo.unsupported,
        )
    }

    /* Finds a zip entry which we assume is a game. Apex only supports single archive games,
       so we are looking for an entry which occupies a large percentage of the archive space.
       This is very fast heuristic to compute and avoids reading the whole stream in most
       scenarios.*/
    fun findGameEntry(
        openedInputStream: ZipInputStream,
        fileSize: Long = -1,
    ): ZipEntry? {
        for (i in 0..MAX_CHECKED_ENTRIES) {
            val entry = openedInputStream.nextEntry ?: break
            if (!isGameEntry(entry, fileSize)) continue
            return entry
        }
        return null
    }

    private fun isGameEntry(
        entry: ZipEntry,
        fileSize: Long,
    ): Boolean {
        if (fileSize <= 0 || entry.compressedSize <= 0) return false
        return (entry.compressedSize.toFloat() / fileSize.toFloat()) > SINGLE_ARCHIVE_THRESHOLD
    }
}
