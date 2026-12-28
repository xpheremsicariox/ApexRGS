package com.pheremsicario.apexrgs.lib.library

import java.io.File
import java.io.FileInputStream
import java.io.IOException
import java.io.InputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder

/** Reads plain ISO 9660 sectors. Disc paths are resolved inside the image only. */
internal class Ps2Iso private constructor(private val image: Ps2Image) {
    class Invalid(reason: String) : IOException(reason)

    data class Disc(
        val title: String?,
        val serial: String?,
        val region: String?,
        val executableSize: Int,
    ) {
        val diagnostic: String
            get() = listOfNotNull("PS2 ISO", serial, region, "BOOT2 ELF ($executableSize bytes)").joinToString(" · ")
    }

    data class Boot(val disc: Disc, val file: File)

    private data class Entry(val offset: Long, val size: Int)

    private val length = image.length

    private fun read(
        offset: Long,
        size: Int,
    ): ByteBuffer {
        if (offset < 0 || size < 0 || offset > length - size) throw Invalid("Truncated PS2 ISO")
        return ByteBuffer.wrap(image.read(offset, size)).order(ByteOrder.LITTLE_ENDIAN)
    }

    private fun entry(
        data: ByteBuffer,
        pos: Int,
        directory: Boolean,
    ): Entry {
        val flags = data.get(pos + 25).toInt()
        if ((flags and 2 != 0) != directory || flags and 0x80 != 0 ||
            data.get(pos + 1).toInt() != 0 || data.getShort(pos + 26).toInt() != 0
        ) {
            throw Invalid("Unsupported ISO extent")
        }
        val offset = (data.getInt(pos + 2).toLong() and 0xffffffffL) * SECTOR
        val size = data.getInt(pos + 10)
        if (size <= 0 || offset > length - size) throw Invalid("Invalid ISO file extent")
        return Entry(offset, size)
    }

    private fun child(
        parent: Entry,
        name: String,
        directory: Boolean = false,
    ): Entry {
        if (parent.size > 1024 * 1024) throw Invalid("ISO directory too large")
        val data = read(parent.offset, parent.size)
        var pos = 0
        while (pos < parent.size) {
            val count = data.get(pos).toInt() and 255
            if (count == 0) {
                pos += SECTOR - pos % SECTOR
                continue
            }
            if (count < 34 || pos + count > parent.size || pos % SECTOR + count > SECTOR) {
                throw Invalid("Damaged ISO directory")
            }
            val chars = data.get(pos + 32).toInt() and 255
            if (chars !in 1..count - 33) throw Invalid("Invalid ISO filename")
            val id = String(data.array(), pos + 33, chars, Charsets.US_ASCII).removeSuffix(";1")
            if (name.equals(id, ignoreCase = true)) return entry(data, pos, directory)
            pos += count
        }
        throw Invalid(if (name == "SYSTEM.CNF") "Missing SYSTEM.CNF" else "BOOT2 target missing")
    }

    private fun resolve(): Pair<Disc, Entry> {
        val volume = read(16L * SECTOR, SECTOR)
        if (volume.get(0).toInt() != 1 || String(volume.array(), 1, 5, Charsets.US_ASCII) != "CD001" ||
            volume.get(6).toInt() != 1 || volume.getShort(128).toInt() != SECTOR ||
            (volume.get(156).toInt() and 255) < 34
        ) {
            throw Invalid("Expected a plain 2048-byte sector ISO 9660 image")
        }
        val declaredLength = (volume.getInt(80).toLong() and 0xffffffffL) * SECTOR
        if (declaredLength > length || declaredLength < 17L * SECTOR) throw Invalid("Invalid ISO volume length")
        val root = entry(volume, 156, true)
        val config = child(root, "SYSTEM.CNF")
        if (config.size > 65536) throw Invalid("Oversized SYSTEM.CNF")
        val text = String(read(config.offset, config.size).array(), Charsets.US_ASCII).trimEnd('\u0000')
        val lines = text.lineSequence().filter { it.substringBefore('=').trim().equals("BOOT2", true) }
        val value = lines.singleOrNull()?.substringAfter('=', "")?.trim()
        val path =
            value?.let { bootLine.matchEntire(it)?.groupValues?.get(1) }
                ?: throw Invalid("Expected one BOOT2 entry in SYSTEM.CNF")
        val parts = path.split('/', '\\')
        if (parts.size > 8 || parts.any { it.isBlank() || it == "." || it == ".." || it.length > 255 }) {
            throw Invalid("Invalid BOOT2 path")
        }
        var parent = root
        for (folder in parts.dropLast(1)) parent = child(parent, folder, directory = true)
        val name = parts.last().uppercase()
        val elf = child(parent, name)
        if (elf.size < 52 || !Ps2Homebrew.matches(read(elf.offset, 52).array().inputStream(), elf.size.toLong())) {
            throw Invalid("BOOT2 target is not a supported R5900 ELF")
        }
        val label = String(volume.array(), 40, 32, Charsets.US_ASCII).trim { it <= ' ' }
        val title =
            label.takeIf { it.isNotBlank() && it.all { c -> c in ' '..'~' } && it.uppercase() !in genericLabels }
                ?.replace('_', ' ')
        val serial = serialFrom(name)
        return Disc(title, serial, regionOf(serial), elf.size) to elf
    }

    private fun stage(
        elf: Entry,
        cache: File,
    ): File {
        // The frontend loads one game at a time. Replace just the previous boot file.
        val target = File(cache, "apexps2-boot.elf")
        val temp = File.createTempFile("apexps2-", ".part", cache)
        try {
            temp.outputStream().use { output ->
                var copied = 0
                while (copied < elf.size) {
                    val count = minOf(65536, elf.size - copied)
                    output.write(image.read(elf.offset + copied, count))
                    copied += count
                }
            }
            if (!temp.renameTo(target)) throw IOException("Cannot stage PS2 executable")
            return target
        } finally {
            temp.delete()
        }
    }

    companion object {
        private const val SECTOR = 2048
        private val genericLabels = setOf("PLAYSTATION", "PLAYSTATION2", "PS2", "DVDROM", "CDROM", "NO NAME")
        private val bootLine = Regex("""(?i)cdrom0:[\\/]([^;:\x00-\x1f]+)(?:;1)?""")
        private val discId = Regex("""([A-Z]{4})[_-](\d{3})\.?(\d{2})""")

        internal fun serialFrom(name: String): String? =
            discId.matchEntire(name.uppercase())?.destructured?.let { (prefix, first, last) -> "$prefix-$first$last" }

        internal fun regionOf(serial: String?): String? =
            when (serial?.substringBefore('-')) {
                "SLUS", "SCUS" -> "North America"
                "SLES", "SCES" -> "Europe"
                "SLPS", "SLPM", "SCPS" -> "Japan"
                "SLKA", "SCKA" -> "Korea"
                "SCAJ", "SLAJ" -> "Asia"
                else -> null
            }

        private fun reader(input: InputStream?): Ps2Iso {
            if (input !is FileInputStream || input.channel.size() <= 0L || input.channel.position() != 0L) {
                throw Invalid("Use a seekable local ISO file")
            }
            return Ps2Iso(Ps2Image.plain(input.channel))
        }

        fun inspect(image: Ps2Image): Disc = Ps2Iso(image).resolve().first

        fun inspect(
            input: InputStream?,
            extension: String = "iso",
        ): Disc =
            input.use {
                if (it !is FileInputStream || it.channel.position() != 0L || it.channel.size() <= 0L) {
                    throw Invalid("Use a seekable local PS2 image")
                }
                Ps2Image.inspect(it, extension, ::inspect)
            }

        fun prepare(
            input: InputStream?,
            cache: File,
        ): Boot =
            input.use {
                val iso = reader(it)
                val (disc, elf) = iso.resolve()
                Boot(disc, iso.stage(elf, cache))
            }
    }
}
