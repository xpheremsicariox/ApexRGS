package com.pheremsicario.apexrgs.lib.game

import java.io.File
import java.io.IOException
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.channels.FileChannel

/** Bounded ISO9660 inspection for uncompressed PS2 discs, including raw CD sectors. */
object Ps2DiscInspector {
    val supportedExtensions = setOf("iso", "bin", "cso", "isz", "cue", "chd", "elf")

    enum class Result {
        PS2,
        NOT_PS2,
        UNREADABLE,
    }

    private const val SECTOR = 2048
    private const val MAX_DIRECTORY = 1024 * 1024
    private const val MAX_CONFIG = 64 * 1024

    fun inspect(file: File): Result =
        try {
            RandomAccessFile(file, "r").use { inspect(it.channel) }
        } catch (_: IOException) {
            Result.UNREADABLE
        }

    // Positional reads only: a virtual SAF descriptor stays open and its
    // offset is untouched, so Direct Load games can be checked without
    // copying a multi-gigabyte disc into cache first.
    fun inspect(channel: FileChannel): Result =
        try {
            val layouts = listOf(2048 to 0, 2352 to 16, 2352 to 24)
            var result = Result.UNREADABLE
            for ((stride, offset) in layouts) {
                result = inspectLayout(channel, stride, offset)
                if (result != Result.UNREADABLE) break
            }
            result
        } catch (_: IOException) {
            Result.UNREADABLE
        }

    fun referencedFileNames(cueText: String): List<String> =
        Regex("""(?im)^\s*FILE\s+(?:"([^"]+)"|(\S+))""")
            .findAll(cueText)
            .map { it.groupValues[1].ifEmpty { it.groupValues[2] } }
            .map { it.substringAfterLast('/').substringAfterLast('\\') }
            .filter { it.isNotEmpty() }
            .toList()

    private fun inspectLayout(
        input: FileChannel,
        stride: Int,
        offset: Int,
    ): Result = inspectLayoutWithConfig(input, stride, offset).first

    private fun readSector(
        input: FileChannel,
        sector: Long,
        stride: Int,
        offset: Int,
    ): ByteArray? {
        val position = sector * stride + offset
        if (position < 0 || position > input.size() - SECTOR) return null
        val buffer = ByteBuffer.allocate(SECTOR)
        var readPosition = position
        while (buffer.hasRemaining()) {
            val read = input.read(buffer, readPosition)
            if (read <= 0) return null
            readPosition += read
        }
        return buffer.array()
    }

    private fun u32(
        data: ByteArray,
        offset: Int,
    ): Long =
        (0..3).fold(0L) { value, index ->
            value or ((data[offset + index].toLong() and 255L) shl (index * 8))
        }

    data class Identity(val serial: String, val executableCrc: String?) {
        val releaseKey: String? get() = executableCrc?.let { "${serial}_$it" }
    }

    // A later track, playlist entry or unrelated sibling must never identify the running game.
    internal fun loadedIdentity(files: List<File>): Identity? {
        val primary = files.firstOrNull() ?: return null
        val image =
            when (primary.extension.lowercase()) {
                "iso", "bin" -> primary
                "cue" -> {
                    if (primary.length() !in 1L..MAX_DIRECTORY.toLong()) return null
                    val track =
                        try {
                            referencedFileNames(primary.readText()).firstOrNull()
                        } catch (_: IOException) {
                            null
                        } ?: return null
                    files.drop(1).singleOrNull { it.name == track } ?: return null
                }
                else -> return null
            }
        return identity(image)
    }

    fun serial(file: File): String? = identity(file)?.serial

    fun identity(file: File): Identity? =
        try {
            RandomAccessFile(file, "r").use { identity(it.channel) }
        } catch (_: IOException) {
            null
        }

    /** Match the actual BOOT2 executable. A title, file name or region alone never enables cheats. */
    fun identity(channel: FileChannel): Identity? {
        try {
            for ((stride, offset) in listOf(2048 to 0, 2352 to 16, 2352 to 24)) {
                val config = inspectLayoutWithConfig(channel, stride, offset).second ?: continue
                val boot =
                    Regex("""(?im)^\s*BOOT2\s*=\s*"?cdrom\d*:[\\/]*([^;\s"]+)""")
                        .find(config)?.groupValues?.get(1) ?: continue
                val match =
                    Regex("""([A-Z]{4})_(\d{3})\.(\d{2})""", RegexOption.IGNORE_CASE)
                        .matchEntire(boot) ?: continue
                val serial = "${match.groupValues[1].uppercase()}-${match.groupValues[2]}${match.groupValues[3]}"
                val crc =
                    try {
                        if (serial in supportedSerials) executableCrc(channel, stride, offset, boot) else null
                    } catch (_: IOException) {
                        null
                    }
                return Identity(serial, crc)
            }
        } catch (_: IOException) {
            return null
        }
        return null
    }

    // Only read executable data for discs with an available preset.
    private val supportedSerials = setOf("SLES-53702", "SLUS-21059", "SCES-50492", "SCUS-97481")

    // PCSX2 game CRC is the XOR of the little-endian 32-bit words in the boot ELF.
    private fun executableCrc(
        input: FileChannel,
        stride: Int,
        offset: Int,
        boot: String,
    ): String? {
        val entry = rootFile(input, stride, offset, boot) ?: return null
        if (entry.size !in 52L..(32L * 1024 * 1024)) return null
        var crc = 0
        var remaining = entry.size
        var sector = entry.extent
        while (remaining > 0) {
            val bytes = readSector(input, sector, stride, offset) ?: return null
            val data = ByteBuffer.wrap(bytes).order(java.nio.ByteOrder.LITTLE_ENDIAN)
            if (sector == entry.extent && data.getInt(0) != 0x464c457f) return null
            repeat(minOf(remaining.toInt(), SECTOR) / 4) { crc = crc xor data.int }
            remaining -= SECTOR
            sector++
        }
        return crc.toUInt().toString(16).uppercase().padStart(8, '0')
    }

    private data class Entry(val extent: Long, val size: Long)

    private fun rootFile(
        input: FileChannel,
        stride: Int,
        offset: Int,
        target: String,
    ): Entry? {
        val pvd = readSector(input, 16L, stride, offset) ?: throw IOException("Missing volume")
        if (pvd[0].toInt() != 1 || String(pvd, 1, 5, Charsets.US_ASCII) != "CD001") {
            throw IOException("Not an ISO volume")
        }
        val root = u32(pvd, 158)
        val size = u32(pvd, 166)
        if (size !in 1..MAX_DIRECTORY.toLong()) throw IOException("Invalid root size")
        for (index in 0 until (size + SECTOR - 1) / SECTOR) {
            val block = readSector(input, root + index, stride, offset) ?: throw IOException("Incomplete root")
            var cursor = 0
            while (cursor < SECTOR) {
                val length = block[cursor].toInt() and 255
                if (length == 0) break
                if (length < 34 || cursor + length > SECTOR) throw IOException("Invalid root entry")
                val nameLength = block[cursor + 32].toInt() and 255
                if (nameLength > length - 33) throw IOException("Invalid file name")
                val name = String(block, cursor + 33, nameLength, Charsets.US_ASCII)
                if (name.substringBefore(';').equals(target, ignoreCase = true)) {
                    return Entry(u32(block, cursor + 2), u32(block, cursor + 10))
                }
                cursor += length
            }
        }
        return null
    }

    private fun inspectLayoutWithConfig(
        input: FileChannel,
        stride: Int,
        offset: Int,
    ): Pair<Result, String?> {
        val entry =
            try {
                rootFile(input, stride, offset, "SYSTEM.CNF")
            } catch (_: IOException) {
                return Result.UNREADABLE to null
            } ?: return Result.NOT_PS2 to null
        if (entry.size !in 1..MAX_CONFIG.toLong()) return Result.UNREADABLE to null
        val config = ByteArray(entry.size.toInt())
        var copied = 0
        while (copied < config.size) {
            val data =
                readSector(input, entry.extent + copied / SECTOR, stride, offset)
                    ?: return Result.UNREADABLE to null
            val count = minOf(SECTOR, config.size - copied)
            data.copyInto(config, copied, 0, count)
            copied += count
        }
        val text = String(config, Charsets.US_ASCII)
        return if (Regex("(?im)^\\s*BOOT2\\s*=").containsMatchIn(text)) {
            Result.PS2 to text
        } else {
            Result.NOT_PS2 to text
        }
    }
}
