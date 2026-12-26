package com.pheremsicario.apexrgs.lib.bios

import com.pheremsicario.apexrgs.common.kotlin.toHexString
import com.pheremsicario.apexrgs.lib.library.SystemID
import java.io.DataInputStream
import java.io.EOFException
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.security.MessageDigest

internal object Ps2Bios {
    // Retail PS2 ROM0 dumps are exactly 4 MiB. No BIOS is bundled or downloaded:
    // only a user-supplied dump matching a known catalog hash is accepted, and
    // only the catalog supplies the destination filename.
    const val SIZE_BYTES = 4 * 1024 * 1024

    fun importFile(
        system: File,
        catalog: List<Bios>,
        input: InputStream,
    ): Boolean {
        val data = ByteArray(SIZE_BYTES)
        DataInputStream(input).use {
            try {
                it.readFully(data)
            } catch (_: EOFException) {
                return false
            }
            if (it.read() != -1) return false
        }
        val id = MessageDigest.getInstance("MD5").digest(data).toHexString()
        val bios = catalog.firstOrNull { it.systemID == SystemID.PS2 && it.md5.equals(id, true) } ?: return false
        val target = File(system, bios.libretroFileName)
        val temp = File.createTempFile("ps2-", ".part", system)
        try {
            temp.writeBytes(data)
            if (!temp.renameTo(target)) throw IOException("Cannot save PS2 BIOS")
            marker(target).createNewFile()
            return true
        } finally {
            temp.delete()
        }
    }

    fun isManual(file: File) = marker(file).isFile

    private fun marker(file: File) = File(file.parentFile, ".${file.name}.imported")
}
