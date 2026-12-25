package com.pheremsicario.apexrgs.lib.bios

import com.pheremsicario.apexrgs.common.kotlin.toHexString
import com.pheremsicario.apexrgs.lib.library.SystemID
import java.io.DataInputStream
import java.io.EOFException
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.security.MessageDigest

internal object Ps1Bios {
    // Only the catalog supplies the destination filename, never the document provider.
    fun importFile(
        system: File,
        catalog: List<Bios>,
        input: InputStream,
    ): Boolean {
        val data = ByteArray(512 * 1024)
        DataInputStream(input).use {
            try {
                it.readFully(data)
            } catch (_: EOFException) {
                return false
            }
            if (it.read() != -1) return false
        }
        val id = MessageDigest.getInstance("MD5").digest(data).toHexString()
        val bios = catalog.firstOrNull { it.systemID == SystemID.PSX && it.md5.equals(id, true) } ?: return false
        val target = File(system, bios.libretroFileName)
        val temp = File.createTempFile("ps1-", ".part", system)
        try {
            temp.writeBytes(data)
            if (!temp.renameTo(target)) throw IOException("Cannot save PS1 BIOS")
            // A manually picked document need not be in any folder scanned by the library.
            marker(target).createNewFile()
            return true
        } finally {
            temp.delete()
        }
    }

    fun isManual(file: File) = marker(file).isFile

    private fun marker(file: File) = File(file.parentFile, ".${file.name}.imported")
}
