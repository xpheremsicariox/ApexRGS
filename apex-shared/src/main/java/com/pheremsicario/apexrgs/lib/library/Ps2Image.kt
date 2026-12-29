package com.pheremsicario.apexrgs.lib.library

import java.io.FileInputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.channels.FileChannel
import java.util.zip.DataFormatException
import java.util.zip.Inflater

/** Bounded random reads for the ISO directory probe. Never unpack a whole disc to identify it. */
internal class Ps2Image(val length: Long, val read: (Long, Int) -> ByteArray) {
    companion object {
        fun plain(channel: FileChannel) = Ps2Image(channel.size()) { offset, size -> channel.bytes(offset, size) }

        fun inspect(
            input: FileInputStream,
            extension: String,
            probe: (Ps2Image) -> Ps2Iso.Disc,
        ): Ps2Iso.Disc {
            val channel = input.channel
            return when (extension.lowercase()) {
                "iso", "mode1/2048" -> probe(plain(channel))
                "mode1/2352" -> probe(sectors(channel.size(), 2352, 16) { pos, size -> channel.bytes(pos, size) })
                "mode2/2352" -> probe(sectors(channel.size(), 2352, 24) { pos, size -> channel.bytes(pos, size) })
                "mode2/2336" -> probe(sectors(channel.size(), 2336, 8) { pos, size -> channel.bytes(pos, size) })
                "cso", "ciso", "zso" -> probe(compressed(channel, extension.equals("ciso", true)))
                "chd" -> Ps2Chd.inspect(input, probe)
                else -> throw Ps2Iso.Invalid("Unsupported PS2 disc format")
            }
        }

        fun sectors(
            physicalSize: Long,
            stride: Int,
            skip: Int,
            source: (Long, Int) -> ByteArray,
        ): Ps2Image {
            if (physicalSize % stride != 0L) throw Ps2Iso.Invalid("Truncated data track")
            return Ps2Image(physicalSize / stride * 2048) { offset, size ->
                val result = ByteArray(size)
                var copied = 0
                while (copied < size) {
                    val pos = offset + copied
                    val within = (pos % 2048).toInt()
                    val count = minOf(2048 - within, size - copied)
                    source(pos / 2048 * stride + skip + within, count).copyInto(result, copied)
                    copied += count
                }
                result
            }
        }

        private fun FileChannel.bytes(
            offset: Long,
            size: Int,
        ): ByteArray {
            val buffer = ByteBuffer.allocate(size)
            while (buffer.hasRemaining()) {
                if (read(buffer, offset + buffer.position()) <= 0) throw Ps2Iso.Invalid("Truncated disc data")
            }
            return buffer.array()
        }

        // ARMSX2 selects the reader from the staged suffix. The scanner still validates BOOT2.
        fun cisoExtension(signature: ByteArray): String =
            when (String(signature, 0, 4, Charsets.US_ASCII)) {
                "CISO" -> "cso"
                "ZISO" -> "zso"
                else -> "iso"
            }

        private fun compressed(
            channel: FileChannel,
            allowPlain: Boolean,
        ): Ps2Image {
            if (channel.size() < 24) throw Ps2Iso.Invalid("Incomplete disc header. Check the download.")
            val header = ByteBuffer.wrap(channel.bytes(0, 24)).order(ByteOrder.LITTLE_ENDIAN)
            val format = cisoExtension(header.array())
            if (format == "iso") {
                if (allowPlain && channel.size() >= 32774 &&
                    String(channel.bytes(32769, 5), Charsets.US_ASCII) == "CD001"
                ) {
                    return plain(channel)
                }
                val message =
                    when (header.getInt(0)) {
                        0xAFBC7A37.toInt() -> "Found a 7z archive. Use the .7z extension and rescan."
                        0x04034B50 -> "Found a ZIP archive. Extract the disc and rescan."
                        0x21726152 -> "Found a RAR archive. Extract the disc and rescan."
                        0x6F43684D -> "Found a CHD header. Use the .chd extension and rescan."
                        else -> "Unrecognized disc header. Check the download or use a PS2 ISO."
                    }
                throw Ps2Iso.Invalid(message)
            }
            // Nintendo sparse CISO has a 32 KiB block map instead of a CSO index.
            // Require the actual disc magic before suggesting a different console.
            if (format == "cso" && header.getInt(4) >= 32768 && header.get(8).toInt() == 1 &&
                channel.size() >= 0x8020
            ) {
                val disc = ByteBuffer.wrap(channel.bytes(0x8000, 32))
                if (disc.getInt(28) == 0xC2339F3D.toInt()) {
                    throw Ps2Iso.Invalid("GameCube CISO. Move this file to the GameCube folder and rescan.")
                }
                if (disc.getInt(24) == 0x5D1C9EA3) throw Ps2Iso.Invalid("Wii CISO. Wii is not supported.")
            }
            val version = header.get(20).toInt() and 255
            if (version > 1) {
                throw Ps2Iso.Invalid("Unsupported ${format.uppercase()} v$version. Convert to PS2 ISO or CSO v1.")
            }
            val length = header.getLong(8)
            val frame = header.getInt(16)
            val shift = header.get(21).toInt()
            if (length !in 34816L..(9L shl 30) || length % 2048 != 0L || shift !in 0..16 ||
                frame !in 2048..1048576 || frame.countOneBits() != 1
            ) {
                throw Ps2Iso.Invalid("Invalid compressed disc size or block layout. Check the original image.")
            }
            val dataStart = 24 + ((length + frame - 1) / frame + 1) * 4
            return Ps2Image(length) { offset, size ->
                val result = ByteArray(size)
                var copied = 0
                while (copied < size) {
                    val pos = offset + copied
                    val block = pos / frame
                    val index = ByteBuffer.wrap(channel.bytes(24 + block * 4, 8)).order(ByteOrder.LITTLE_ENDIAN)
                    val entry = index.int
                    val start = (entry.toLong() and 0x7fffffff) shl shift
                    val end = (index.int.toLong() and 0x7fffffff) shl shift
                    val expected = minOf(frame.toLong(), length - block * frame).toInt()
                    if (start < dataStart || end > channel.size() || end - start !in 1L..(frame + 65536L)) {
                        throw Ps2Iso.Invalid("Damaged CSO index")
                    }
                    val within = (pos % frame).toInt()
                    val count = minOf(expected - within, size - copied)
                    if (entry < 0) {
                        if (end - start < expected) throw Ps2Iso.Invalid("Truncated CSO block")
                        channel.bytes(start + within, count).copyInto(result, copied)
                    } else {
                        val encoded = channel.bytes(start, (end - start).toInt())
                        val decoded = if (format == "zso") lz4(encoded, expected) else inflate(encoded, expected)
                        decoded.copyInto(result, copied, within, within + count)
                    }
                    copied += count
                }
                result
            }
        }

        private fun inflate(
            data: ByteArray,
            size: Int,
        ): ByteArray {
            val inflater = Inflater(true)
            try {
                inflater.setInput(data)
                val decoded = ByteArray(size)
                if (inflater.inflate(decoded) != size) throw Ps2Iso.Invalid("Short CSO block")
                return decoded
            } catch (_: DataFormatException) {
                throw Ps2Iso.Invalid("Invalid CSO compression")
            } finally {
                inflater.end()
            }
        }

        // ZSO uses raw LZ4 blocks. Stop at the known block size before alignment padding.
        private fun lz4(
            data: ByteArray,
            size: Int,
        ): ByteArray {
            val output = ByteArray(size)
            var src = 0
            var dst = 0

            fun invalid(): Nothing = throw Ps2Iso.Invalid("Invalid ZSO block")

            fun next() = if (src < data.size) data[src++].toInt() and 255 else invalid()

            fun length(nibble: Int): Int {
                var count = nibble
                if (count == 15) {
                    do {
                        val extra = next()
                        count += extra
                    } while (extra == 255)
                }
                return count
            }
            while (dst < size) {
                val token = next()
                val literals = length(token shr 4)
                if (literals > size - dst || literals > data.size - src) invalid()
                data.copyInto(output, dst, src, src + literals)
                src += literals
                dst += literals
                if (dst == size) break
                val distance = next() + (next() shl 8)
                val match = length(token and 15) + 4
                if (distance !in 1..dst || match > size - dst) invalid()
                repeat(match) {
                    output[dst] = output[dst - distance]
                    dst++
                }
            }
            return output
        }
    }
}
