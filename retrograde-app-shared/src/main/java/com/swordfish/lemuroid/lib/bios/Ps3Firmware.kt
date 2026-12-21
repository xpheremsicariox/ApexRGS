package com.swordfish.lemuroid.lib.bios

import java.io.DataInputStream
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.nio.ByteBuffer

/** RPCS3 installs the update at first boot and validates the contents itself. */
internal class Ps3Firmware(system: File) {
    private val directory = File(system, "rpcs3")
    private val update = File(directory, FILE_NAME)
    private val installed = File(directory, "dev_flash/sys/external/liblv2.sprx")

    fun available(): Boolean = installed.length() > 0 || update.length() >= HEADER_SIZE

    fun stage(
        size: Long,
        open: () -> InputStream?,
    ): Boolean {
        if (installed.length() > 0) return true
        if (size > MAX_SIZE || (size > 0 && size < HEADER_SIZE)) return false
        if (!directory.mkdirs() && !directory.isDirectory) throw IOException("Cannot create firmware directory")
        val temp = File.createTempFile("update-", ".part", directory)
        try {
            val input = open() ?: return false
            DataInputStream(input.buffered()).use { source ->
                val header = ByteArray(HEADER_SIZE)
                source.readFully(header)
                val expected = expectedSize(header) ?: return false
                if (size > 0 && size < expected) return false
                temp.outputStream().use { output ->
                    output.write(header)
                    val buffer = ByteArray(64 * 1024)
                    var total = HEADER_SIZE.toLong()
                    while (true) {
                        val read = source.read(buffer)
                        if (read == -1) break
                        total += read
                        if (total > MAX_SIZE) return false
                        output.write(buffer, 0, read)
                    }
                    if (total < expected || (size > 0 && total != size)) return false
                }
            }
            if (!temp.renameTo(update)) throw IOException("Cannot stage firmware")
            return true
        } finally {
            temp.delete()
        }
    }

    private fun expectedSize(header: ByteArray): Long? {
        val fields = ByteBuffer.wrap(header)
        if (fields.long != 0x5343455546000000L) return null // SCEUF followed by three zero bytes
        val count = fields.getLong(24)
        val headerLength = fields.getLong(32)
        val dataLength = fields.getLong(40)
        if (headerLength !in HEADER_SIZE.toLong()..MAX_SIZE) return null
        if (dataLength !in 1L..(MAX_SIZE - headerLength)) return null
        // Every PUP member has a 32-byte file entry and a 32-byte hash entry.
        if (count !in 1L..((headerLength - HEADER_SIZE) / 64)) return null
        return headerLength + dataLength
    }

    companion object {
        const val FILE_NAME = "PS3UPDAT.PUP"
        private const val HEADER_SIZE = 48
        private const val MAX_SIZE = 512L * 1024 * 1024
    }
}
