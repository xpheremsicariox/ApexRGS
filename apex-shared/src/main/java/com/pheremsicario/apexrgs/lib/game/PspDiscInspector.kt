package com.pheremsicario.apexrgs.lib.game

import java.io.File
import java.io.IOException
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.channels.FileChannel
import java.util.zip.DataFormatException
import java.util.zip.Inflater

/** Read DISC_ID from PARAM.SFO without staging the disc or moving the Direct Load descriptor. */
object PspDiscInspector {
    private const val SECTOR = 2048
    private const val MAX_SFO = 65536
    private val serial = Regex("[A-Z]{4}[0-9]{5}")

    fun identify(file: File): String? =
        try {
            RandomAccessFile(file, "r").use { identify(it.channel) }
        } catch (_: IOException) {
            null
        }

    fun identify(input: FileChannel): String? =
        try {
            val header = input.readAt(0, 24)
            val data =
                when (header.getInt(0)) {
                    0x50425000 -> {
                        val start = header.getInt(8)
                        val end = header.getInt(12)
                        require(start >= 40 && end > start && end - start <= MAX_SFO)
                        input.readAt(start.toLong(), end - start)
                    }
                    0x4F534943 -> {
                        require(header.getInt(16) == SECTOR && header.get(20).toInt() in 0..1)
                        val alignment = header.get(21).toInt()
                        require(alignment in 0..12)
                        iso { sector -> input.compressedSector(sector, alignment) }
                    }
                    else -> iso { sector -> input.readAt(sector.toLong() * SECTOR, SECTOR) }
                }
            discId(data)
        } catch (_: IOException) {
            null
        } catch (_: DataFormatException) {
            null
        } catch (_: IllegalArgumentException) {
            null
        } catch (_: IndexOutOfBoundsException) {
            null
        }

    private fun FileChannel.readAt(
        offset: Long,
        count: Int,
    ): ByteBuffer {
        require(offset >= 0 && offset <= size() - count)
        val buffer = ByteBuffer.allocate(count).order(ByteOrder.LITTLE_ENDIAN)
        while (buffer.hasRemaining()) {
            if (read(buffer, offset + buffer.position()) <= 0) throw IOException("Incomplete PSP image")
        }
        buffer.rewind()
        return buffer
    }

    private fun FileChannel.compressedSector(
        sector: Int,
        alignment: Int,
    ): ByteBuffer {
        val index = readAt(24L + sector * 4L, 8)
        val entry = index.int
        val start = (entry.toLong() and 0x7fffffffL) shl alignment
        if (entry < 0) return readAt(start, SECTOR)
        val end = (index.int.toLong() and 0x7fffffffL) shl alignment
        require(end - start in 1L..8192L)
        val compressed = readAt(start, (end - start).toInt())
        val inflater = Inflater(true)
        try {
            inflater.setInput(compressed.array())
            val output = ByteArray(SECTOR)
            require(inflater.inflate(output) == SECTOR)
            return ByteBuffer.wrap(output).order(ByteOrder.LITTLE_ENDIAN)
        } finally {
            inflater.end()
        }
    }

    private data class Record(val block: Int, val size: Int)

    private fun ByteBuffer.record(offset: Int) = Record(getInt(offset + 2), getInt(offset + 10))

    private fun iso(read: (Int) -> ByteBuffer): ByteBuffer {
        val volume = read(16)
        require(volume.get(0).toInt() == 1 && String(volume.array(), 1, 5, Charsets.US_ASCII) == "CD001")
        var directory = volume.record(156)
        for (target in listOf("PSP_GAME", "PARAM.SFO")) {
            require(directory.block > 0 && directory.size in 1..262144)
            var found: Record? = null
            for (index in 0 until (directory.size + SECTOR - 1) / SECTOR) {
                val data = read(directory.block + index)
                var pos = 0
                while (pos < SECTOR) {
                    val size = data.get(pos).toInt() and 255
                    if (size == 0) break
                    require(size >= 34 && pos + size <= SECTOR)
                    val length = data.get(pos + 32).toInt() and 255
                    require(length <= size - 33)
                    val name = String(data.array(), pos + 33, length, Charsets.US_ASCII)
                    if (name.substringBefore(';').equals(target, ignoreCase = true)) {
                        found = data.record(pos)
                        break
                    }
                    pos += size
                }
                if (found != null) break
            }
            directory = requireNotNull(found)
        }
        require(directory.block > 0 && directory.size in 20..MAX_SFO)
        val output = ByteBuffer.allocate(directory.size).order(ByteOrder.LITTLE_ENDIAN)
        var sector = directory.block
        while (output.hasRemaining()) {
            output.put(read(sector++).array(), 0, minOf(SECTOR, output.remaining()))
        }
        return output
    }

    private fun discId(sfo: ByteBuffer): String? {
        require(sfo.getInt(0) == 0x46535000)
        val keys = sfo.getInt(8)
        val values = sfo.getInt(12)
        val count = sfo.getInt(16)
        require(count in 1..256 && keys >= 20 + count * 16 && keys < values && values < sfo.capacity())
        repeat(count) { i ->
            val entry = 20 + i * 16
            val key = keys + (sfo.getShort(entry).toInt() and 65535)
            if (key + 8 <= values && String(sfo.array(), key, 8, Charsets.US_ASCII) == "DISC_ID\u0000") {
                val pos = values + sfo.getInt(entry + 12)
                require(pos in values..sfo.capacity() - 10 && sfo.getInt(entry + 4) >= 10)
                require(sfo.get(pos + 9).toInt() == 0)
                return String(sfo.array(), pos, 9, Charsets.US_ASCII).takeIf(serial::matches)
            }
        }
        return null
    }
}
