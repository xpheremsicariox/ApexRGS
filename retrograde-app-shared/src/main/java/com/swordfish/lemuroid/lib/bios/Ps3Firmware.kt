package com.swordfish.lemuroid.lib.bios

import com.swordfish.lemuroid.common.kotlin.toHexString
import java.io.DataInputStream
import java.io.EOFException
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.net.URL
import java.nio.ByteBuffer
import java.security.DigestInputStream
import java.security.MessageDigest
import javax.net.ssl.HttpsURLConnection

enum class Ps3FirmwareStatus { MISSING, STAGED, INSTALLED }

/** RPCS3 installs the update at first boot and validates the contents itself. */
internal class Ps3Firmware(system: File) {
    private val directory = File(system, "rpcs3")
    private val update = File(directory, FILE_NAME)
    private val installed = File(directory, "dev_flash/sys/external/liblv2.sprx")

    fun status(): Ps3FirmwareStatus =
        when {
            installed.length() > 0 -> Ps3FirmwareStatus.INSTALLED
            update.length() >= HEADER_SIZE -> Ps3FirmwareStatus.STAGED
            else -> Ps3FirmwareStatus.MISSING
        }

    fun available(): Boolean = status() != Ps3FirmwareStatus.MISSING

    fun download(progress: (Int) -> Unit): Boolean {
        if (status() == Ps3FirmwareStatus.INSTALLED) return true
        val connection = URL(SONY_URL).openConnection() as HttpsURLConnection
        try {
            connection.instanceFollowRedirects = false
            connection.connectTimeout = 15000
            connection.readTimeout = 15000
            if (connection.responseCode != 200) throw IOException("PS3 update unavailable")
            return stage(SONY_SIZE, SONY_SHA256, progress) { connection.inputStream }
        } finally {
            connection.disconnect()
        }
    }

    fun stage(
        size: Long,
        expectedSha256: String? = null,
        progress: (Int) -> Unit = {},
        open: () -> InputStream?,
    ): Boolean {
        if (installed.length() > 0) return true
        if (size > MAX_SIZE || (size > 0 && size < HEADER_SIZE)) return false
        if (!directory.mkdirs() && !directory.isDirectory) throw IOException("Cannot create firmware directory")
        val temp = File.createTempFile("update-", ".part", directory)
        try {
            val input = open() ?: return false
            val digest = expectedSha256?.let { MessageDigest.getInstance("SHA-256") }
            val checked = if (digest == null) input else DigestInputStream(input, digest)
            DataInputStream(checked.buffered()).use { source ->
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
                        if (total > MAX_SIZE || (size > 0 && total > size)) return false
                        output.write(buffer, 0, read)
                        progress((total * 100 / expected).coerceAtMost(99).toInt())
                    }
                    if (total < expected || (size > 0 && total != size)) return false
                }
            }
            if (digest != null && !digest.digest().toHexString().equals(expectedSha256, true)) return false
            progress(100)
            if (!temp.renameTo(update)) throw IOException("Cannot stage firmware")
            return true
        } catch (_: EOFException) {
            return false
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
        // Official PS3 system software 4.93. Refresh these three values together.
        private const val SONY_URL =
            "https://dus01.ps3.update.playstation.net/update/ps3/image/us/" +
                "2026_0318_a2b60b6ac1d2e49e230144345616927c/PS3UPDAT.PUP"
        private const val SONY_SIZE = 206197916L
        private const val SONY_SHA256 = "158471fd834f8ea8036136b6aab43cd86c7ba73d79ca30e0af3c0fe0001cf365"
        const val FILE_NAME = "PS3UPDAT.PUP"
        private const val HEADER_SIZE = 48
        private const val MAX_SIZE = 512L * 1024 * 1024
    }
}
