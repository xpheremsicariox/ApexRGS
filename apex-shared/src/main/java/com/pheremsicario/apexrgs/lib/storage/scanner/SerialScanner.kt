package com.pheremsicario.apexrgs.lib.storage.scanner

import com.pheremsicario.apexrgs.common.files.FileUtils
import com.pheremsicario.apexrgs.common.kotlin.indexOf
import com.pheremsicario.apexrgs.common.kotlin.kiloBytes
import com.pheremsicario.apexrgs.common.kotlin.megaBytes
import com.pheremsicario.apexrgs.common.kotlin.startsWithAny
import com.pheremsicario.apexrgs.lib.library.SystemID
import timber.log.Timber
import java.io.ByteArrayInputStream
import java.io.InputStream
import java.nio.charset.Charset
import kotlin.math.ceil
import kotlin.math.roundToInt

object SerialScanner {
    private val READ_BUFFER_SIZE = 64.kiloBytes()

    data class DiskInfo(val serial: String?, val systemID: SystemID?)

    @ExperimentalUnsignedTypes
    private val MAGIC_NUMBERS =
        listOf(
            MagicNumber(
                0x0010,
                ubyteArrayOf(
                    0x53U,
                    0x45U,
                    0x47U,
                    0x41U,
                    0x44U,
                    0x49U,
                    0x53U,
                    0x43U,
                    0x53U,
                    0x59U,
                    0x53U,
                    0x54U,
                    0x45U,
                    0x4dU,
                ).toByteArray(),
                SystemID.SEGACD,
            ),
            MagicNumber(
                0x8008,
                ubyteArrayOf(
                    0x50U,
                    0x4cU,
                    0x41U,
                    0x59U,
                    0x53U,
                    0x54U,
                    0x41U,
                    0x54U,
                    0x49U,
                    0x4fU,
                    0x4eU,
                ).toByteArray(),
                SystemID.PSX,
            ),
            MagicNumber(
                0x9320,
                ubyteArrayOf(
                    0x50U,
                    0x4cU,
                    0x41U,
                    0x59U,
                    0x53U,
                    0x54U,
                    0x41U,
                    0x54U,
                    0x49U,
                    0x4fU,
                    0x4eU,
                ).toByteArray(),
                SystemID.PSX,
            ),
            MagicNumber(
                0x8008,
                ubyteArrayOf(0x50U, 0x53U, 0x50U, 0x20U, 0x47U, 0x41U, 0x4dU, 0x45U).toByteArray(),
                SystemID.PSP,
            ),
        )

    private val SEGA_CD_REGEX = Regex("([A-Z]+)?-?([0-9]+) ?-?([0-9]*)")

    private val PS_SERIAL_REGEX = Regex("^([A-Z]+)-?([0-9]+)")
    private val PS_SERIAL_REGEX2 = Regex("^([A-Z]+)_?([0-9]{3})\\.([0-9]{2})")

    private const val PS_SERIAL_MAX_SIZE = 12

    private const val DISC_PREFIX_SIZE = 4 * 1024 * 1024
    private const val SECTOR_SIZE = 2048
    private const val MAX_DIRECTORY_SIZE = 1024 * 1024
    private const val MAX_CONFIG_SIZE = 64 * 1024
    private val BOOT2_REGEX = Regex("(?im)^\\s*BOOT2\\s*=")

    private val PSX_BASE_SERIALS =
        listOf(
            "CPCS",
            "SCES",
            "SIPS",
            "SLKA",
            "SLPS",
            "SLUS",
            "ESPM",
            "SLED",
            "SCPS",
            "SCAJ",
            "PAPX",
            "SLES",
            "HPS",
            "LSP",
            "SLPM",
            "SCUS",
            "SCED",
        )

    private val PSP_BASE_SERIALS =
        listOf(
            "ULES",
            "ULUS",
            "ULJS",
            "ULEM",
            "ULUM",
            "ULJM",
            "ULKS",
            "ULAS",
            "UCES",
            "UCUS",
            "UCJS",
            "UCAS",
            "NPEH",
            "NPUH",
            "NPJH",
            "NPEG",
            "NPEX",
            "NPUG",
            "NPJG",
            "NPJJ",
            "NPHG",
            "NPEZ",
            "NPUZ",
            "NPJZ",
            "NPUF",
            "NPUZ",
            "NPUG",
            "NPUX",
        )

    fun extractInfo(
        fileName: String,
        openStream: () -> InputStream?,
    ): DiskInfo {
        // Most cartridge ROMs have no disc serial. Avoid opening a second file descriptor for them.
        val parse: (InputStream) -> DiskInfo =
            when (FileUtils.extractExtension(fileName)) {
                "pbp" -> ::extractInfoForPBP
                "iso", "bin" -> ::standardExtractInfo
                "3ds" -> ::extractInfoFor3DS
                else -> return DiskInfo(null, null)
            }
        return openStream()?.buffered(READ_BUFFER_SIZE)?.use(parse) ?: DiskInfo(null, null)
    }

    private fun standardExtractInfo(openedStream: InputStream): DiskInfo {
        openedStream.mark(READ_BUFFER_SIZE)
        val header = readByteArray(openedStream, ByteArray(READ_BUFFER_SIZE))

        val detectedSystem =
            MAGIC_NUMBERS
                .firstOrNull {
                    header.copyOfRange(it.offset, it.offset + it.numbers.size).contentEquals(it.numbers)
                }
                ?.systemID

        Timber.d("SystemID detected via magic numbers: $detectedSystem")

        openedStream.reset()

        return when (detectedSystem) {
            SystemID.SEGACD ->
                runCatching { extractInfoForSegaCD(openedStream) }
                    .getOrDefault(DiskInfo(null, SystemID.SEGACD))

            SystemID.PSX ->
                runCatching { extractInfoForPlayStation(openedStream) }
                    .getOrDefault(DiskInfo(null, SystemID.PSX))

            SystemID.PSP ->
                runCatching { extractInfoForPSP(openedStream) }
                    .getOrDefault(DiskInfo(null, SystemID.PSP))

            else -> DiskInfo(null, null)
        }
    }

    private fun extractInfoFor3DS(openedStream: InputStream): DiskInfo {
        Timber.d("Parsing 3DS game")
        openedStream.mark(0x2000)
        openedStream.skip(0x1150)

        val rawSerial = String(readByteArray(openedStream, ByteArray(10)), Charsets.US_ASCII)

        openedStream.reset()

        Timber.d("Found 3DS serial: $rawSerial")
        return DiskInfo(rawSerial, SystemID.NINTENDO_3DS)
    }

    private fun extractInfoForSegaCD(openedStream: InputStream): DiskInfo {
        Timber.d("Parsing SegaCD game")
        openedStream.mark(20000)
        openedStream.skip(0x193)

        val rawSerial = String(readByteArray(openedStream, ByteArray(16)), Charsets.US_ASCII)

        Timber.d("Detected SegaCD raw serial read: $rawSerial")

        openedStream.reset()
        openedStream.skip(0x200)

        val regionID = String(readByteArray(openedStream, ByteArray(1)), Charsets.US_ASCII)

        Timber.d("Detected SegaCD region: $regionID")

        val groups = SEGA_CD_REGEX.find(rawSerial)?.groupValues

        // The following rules come from here: https://github.com/libretro/RetroArch/pull/11719/files
        // and some guess work. They are by no means complete.
        val prefix = groups?.get(1)
        val num = groups?.get(2)
        var postfix = groups?.get(3)

        if (regionID == "E") {
            postfix = "50"
        }

        if (postfix == "00") {
            postfix = null
        }

        val finalSerial =
            sequenceOf(prefix, num, postfix)
                .filterNotNull()
                .filter { it.isNotBlank() }
                .joinToString("-") { it.trim() }

        Timber.i("SegaCD final serial: $finalSerial")
        return DiskInfo(finalSerial, SystemID.SEGACD)
    }

    private fun extractInfoForPSX(openedStream: InputStream): DiskInfo {
        val headerSize = 64.kiloBytes()
        if (openedStream.available() < headerSize) {
            return DiskInfo(null, null)
        }

        return textSearch(PSX_BASE_SERIALS, openedStream, PS_SERIAL_MAX_SIZE, headerSize)
            .mapNotNull { serial -> parsePSXSerial(serial) }
            .mapNotNull { serial -> DiskInfo(serial, SystemID.PSX) }
            .firstOrNull() ?: DiskInfo(null, SystemID.PSX)
    }

    // PS1 and PS2 discs share the PLAYSTATION ISO9660 system identifier and
    // serial prefixes such as SLUS/SLES, so the magic number alone cannot
    // tell them apart. SYSTEM.CNF can: PS2 discs boot with BOOT2, PS1 discs
    // with BOOT. Inspect a bounded prefix; GameLoader re-checks the whole
    // disc with random access before a PS1 core may launch it.
    private fun extractInfoForPlayStation(openedStream: InputStream): DiskInfo {
        val prefix = readPrefix(openedStream)
        val system = playStationDiscSystem(prefix) ?: SystemID.PSX
        val serial =
            runCatching { extractInfoForPSX(ByteArrayInputStream(prefix)).serial }
                .getOrNull()
        return DiskInfo(serial, system)
    }

    private fun readPrefix(openedStream: InputStream): ByteArray {
        val prefix = ByteArray(DISC_PREFIX_SIZE)
        var read = 0
        while (read < prefix.size) {
            val count = openedStream.read(prefix, read, prefix.size - read)
            if (count < 0) break
            read += count
        }
        return prefix.copyOf(read)
    }

    private fun playStationDiscSystem(prefix: ByteArray): SystemID? {
        val layouts = listOf(2048 to 0, 2352 to 16, 2352 to 24)
        for ((stride, offset) in layouts) {
            val system = playStationDiscSystem(prefix, stride, offset)
            if (system != null) return system
        }
        return null
    }

    private fun playStationDiscSystem(
        prefix: ByteArray,
        stride: Int,
        offset: Int,
    ): SystemID? {
        val pvd = sectorOffset(prefix, 16, stride, offset) ?: return null
        if (prefix[pvd].toInt() != 1 || String(prefix, pvd + 1, 5, Charsets.US_ASCII) != "CD001") {
            return null
        }
        val root = u32(prefix, pvd + 158)
        val size = u32(prefix, pvd + 166)
        if (size !in 1..MAX_DIRECTORY_SIZE.toLong()) return null
        val sectors = (size + SECTOR_SIZE - 1) / SECTOR_SIZE
        for (index in 0 until sectors) {
            val block = sectorOffset(prefix, root + index, stride, offset) ?: return null
            var cursor = block
            while (cursor < block + SECTOR_SIZE) {
                val length = prefix[cursor].toInt() and 255
                if (length == 0) break
                if (length < 34 || cursor + length > block + SECTOR_SIZE) return null
                val nameLength = prefix[cursor + 32].toInt() and 255
                if (nameLength > length - 33) return null
                val name = String(prefix, cursor + 33, nameLength, Charsets.US_ASCII)
                if (name.substringBefore(';').equals("SYSTEM.CNF", ignoreCase = true)) {
                    val extent = u32(prefix, cursor + 2)
                    val configSize = u32(prefix, cursor + 10)
                    if (configSize !in 1..MAX_CONFIG_SIZE.toLong()) return null
                    val config =
                        readSectors(prefix, extent, configSize.toInt(), stride, offset)
                            ?: return null
                    val text = String(config, Charsets.US_ASCII)
                    return if (BOOT2_REGEX.containsMatchIn(text)) SystemID.PS2 else SystemID.PSX
                }
                cursor += length
            }
        }
        return null
    }

    private fun readSectors(
        prefix: ByteArray,
        firstSector: Long,
        size: Int,
        stride: Int,
        offset: Int,
    ): ByteArray? {
        val result = ByteArray(size)
        var copied = 0
        while (copied < size) {
            val sector =
                sectorOffset(prefix, firstSector + copied / SECTOR_SIZE, stride, offset)
                    ?: return null
            val count = minOf(SECTOR_SIZE, size - copied)
            prefix.copyInto(result, copied, sector, sector + count)
            copied += count
        }
        return result
    }

    private fun sectorOffset(
        prefix: ByteArray,
        sector: Long,
        stride: Int,
        offset: Int,
    ): Int? {
        val position = sector * stride + offset
        if (position < 0 || position > prefix.size - SECTOR_SIZE) return null
        return position.toInt()
    }

    private fun u32(
        data: ByteArray,
        offset: Int,
    ): Long =
        (0..3).fold(0L) { value, index ->
            value or ((data[offset + index].toLong() and 255L) shl (index * 8))
        }

    private fun extractInfoForPSP(openedStream: InputStream): DiskInfo {
        val headerSize = 64.kiloBytes()
        if (openedStream.available() < headerSize) {
            return DiskInfo(null, null)
        }

        return textSearch(PSP_BASE_SERIALS, openedStream, PS_SERIAL_MAX_SIZE, headerSize)
            .mapNotNull { serial -> parsePSXSerial(serial) }
            .mapNotNull { serial -> DiskInfo(serial, SystemID.PSP) }
            .firstOrNull() ?: DiskInfo(null, SystemID.PSP)
    }

    private fun extractInfoForPBP(openedStream: InputStream): DiskInfo {
        val headerSize = 2.megaBytes()
        if (openedStream.available() < headerSize) {
            return DiskInfo(null, null)
        }

        val queries = (PSP_BASE_SERIALS + PSX_BASE_SERIALS)

        return textSearch(queries, openedStream, PS_SERIAL_MAX_SIZE, headerSize)
            .mapNotNull { serial -> parsePSXSerial(serial) }
            .mapNotNull { serial ->
                when {
                    serial.startsWithAny(PSX_BASE_SERIALS) -> DiskInfo(serial, SystemID.PSX)
                    serial.startsWithAny(PSP_BASE_SERIALS) -> DiskInfo(serial, SystemID.PSP)
                    else -> DiskInfo(serial, null)
                }
            }
            .firstOrNull() ?: DiskInfo(null, null)
    }

    private fun parsePSXSerial(serial: String): String? {
        return sequenceOf(
            PS_SERIAL_REGEX.find(serial)?.groupValues?.let { "${it[1]}-${it[2]}" },
            PS_SERIAL_REGEX2.find(serial)?.groupValues?.let { "${it[1]}-${it[2]}${it[3]}" },
        ).filter { it != null }
            .firstOrNull()
    }

    private fun textSearch(
        queries: List<String>,
        openedStream: InputStream,
        resultSize: Int,
        streamSize: Int,
        windowSize: Int = 8.kiloBytes(),
        skipSize: Int = windowSize - resultSize,
        charset: Charset = Charsets.US_ASCII,
    ): Sequence<String> {
        val byteQueries = queries.map { it.toByteArray(charset) }
        return movingWidnowSequence(openedStream, windowSize, (skipSize).toLong())
            .take(ceil(streamSize.toDouble() / skipSize.toDouble()).roundToInt())
            .flatMap { serial ->
                byteQueries.asSequence()
                    .map { serial.indexOf(it) }
                    .filter { it >= 0 }
                    .map { serial to it }
            }
            .map { (bytes, index) ->
                val serialBytes = bytes.copyOfRange(index, index + resultSize)
                String(serialBytes, charset)
            }
            .filterNotNull()
    }

    private fun movingWidnowSequence(
        inputStream: InputStream,
        windowSize: Int,
        windowSkip: Long,
    ) = sequence {
        val buffer = ByteArray(windowSize)
        do {
            inputStream.mark(windowSize)
            yield(readByteArray(inputStream, buffer))
            inputStream.reset()
        } while (inputStream.skip(windowSkip) != 0L)
    }

    private fun readByteArray(
        inputStream: InputStream,
        byteArray: ByteArray,
    ): ByteArray {
        val readBytes = inputStream.read(byteArray)
        return if (readBytes < byteArray.size) {
            byteArray.copyOf(readBytes)
        } else {
            byteArray
        }
    }
}
