package com.pheremsicario.apexrgs.lib.bios

import com.pheremsicario.apexrgs.common.kotlin.toHexString
import com.pheremsicario.apexrgs.lib.library.SystemFolders
import com.pheremsicario.apexrgs.lib.library.SystemID
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.security.MessageDigest

internal const val MAX_FIRMWARE_BYTES = 4 * 1024 * 1024

private fun readFirmware(input: InputStream): ByteArray? =
    input.use {
        val output = ByteArrayOutputStream()
        val buffer = ByteArray(8192)
        while (true) {
            val count = it.read(buffer)
            if (count < 0) break
            if (count == 0 || output.size() + count > MAX_FIRMWARE_BYTES) return null
            output.write(buffer, 0, count)
        }
        output.toByteArray()
    }

private fun firmwareHash(data: ByteArray) = MessageDigest.getInstance("MD5").digest(data).toHexString()

internal fun firmwareMatches(
    file: File,
    bios: Bios,
): Boolean = identifyFirmware(file, listOf(bios)) != null

internal fun identifyFirmware(
    file: File,
    variants: List<Bios>,
): Bios? {
    if (!file.isFile) return null
    return runCatching {
        val digest = MessageDigest.getInstance("MD5")
        file.inputStream().use { input ->
            val buffer = ByteArray(8192)
            var size = 0
            while (true) {
                val count = input.read(buffer)
                if (count < 0) break
                size += count
                if (count == 0 || size > MAX_FIRMWARE_BYTES) return null
                digest.update(buffer, 0, count)
            }
        }
        val hash = digest.digest().toHexString()
        variants.firstOrNull { it.md5.equals(hash, ignoreCase = true) }
    }.getOrNull()
}

internal fun biosDirectory(
    system: File,
    systemID: SystemID,
): File = File(system, "bios/${SystemFolders.folderName(systemID)}")

internal fun importKnownFirmware(
    system: File,
    catalog: List<Bios>,
    input: InputStream,
    manual: Boolean,
    timestamp: Long = System.currentTimeMillis(),
): Boolean {
    val data = readFirmware(input) ?: return false
    val hash = firmwareHash(data)
    val matches =
        catalog
            .filter { it.md5.equals(hash, ignoreCase = true) }
            .filter { it.systemID != SystemID.PSX || data.size == 512 * 1024 }
            .filter { it.systemID != SystemID.PS2_DISC || data.size == MAX_FIRMWARE_BYTES }
            .distinctBy { it.libretroFileName }
    if (matches.isEmpty()) return false
    for (bios in matches) {
        val target = File(system, bios.libretroFileName)
        val marker = File(system, ".${target.name}.imported")
        if (!manual && marker.isFile) continue
        if (!firmwareMatches(target, bios)) {
            val temp = File.createTempFile("firmware-", ".part", system)
            try {
                temp.writeBytes(data)
                if (!temp.renameTo(target)) throw IOException("Cannot save firmware")
            } finally {
                temp.delete()
            }
        }
        target.setLastModified(timestamp)
        if (manual) marker.createNewFile()
        // Derive the folder from the verified catalog entry, never from the picked filename.
        if (manual && bios.systemID in SystemFolders.BIOS_REQUIRED_SYSTEMS) {
            val mirrorDirectory = biosDirectory(system, bios.systemID)
            mirrorDirectory.mkdirs()
            val mirror = File(mirrorDirectory, bios.libretroFileName)
            if (!firmwareMatches(mirror, bios)) {
                val temp = File.createTempFile("firmware-", ".part", mirrorDirectory)
                try {
                    temp.writeBytes(data)
                    if (!temp.renameTo(mirror)) throw IOException("Cannot save firmware")
                } finally {
                    temp.delete()
                }
            }
        }
        if (bios.systemID == SystemID.PS2_DISC) {
            val ps2 = catalog.filter { it.systemID == SystemID.PS2_DISC }
            if (!Ps2BiosStore(system, ps2).activateIfEmpty(bios)) return false
        }
    }
    return true
}

internal fun regionalFirmwareCandidates(
    title: String,
    regionalFiles: Map<String, String>,
): List<String> {
    val labels =
        Regex("\\(([^)]+)\\)").findAll(title)
            .flatMap { it.groupValues[1].split(',', ';').asSequence() }
            .map { it.trim().lowercase() }
            .map {
                when (it) {
                    "us", "u", "ntsc-u", "ntsc-u/c", "north america" -> "usa"
                    "eu", "e", "pal", "australia", "uk" -> "europe"
                    "jp", "j", "ntsc-j" -> "japan"
                    else -> it
                }
            }.toSet()
    val known = regionalFiles.filterKeys { it.lowercase() in labels }.values.toList()
    return known.ifEmpty { regionalFiles.values.toList() }.distinct()
}
