package com.pheremsicario.apexrgs.lib.library

import java.io.File
import java.io.InputStream

/** Keep all PS2 image routing behind both an explicit folder and a verified BOOT2 target. */
internal object Ps2Disc {
    private val track = Regex("""(?i)TRACK\s+01\s+(MODE1/2048|MODE1/2352|MODE2/2352|MODE2/2336)""")
    private val binary = Regex("""(?i)FILE\s+(?:"([^"]+)"|(\S+))\s+BINARY""")
    private val index = Regex("""(?i)INDEX\s+01\s+00:00:00""")

    // ARMSX2 opens one data image by extension. Never pass a text sheet or follow paths from it.
    fun dataMode(
        input: InputStream?,
        sibling: String,
    ): String {
        val bytes = ByteArray(65537)
        var size = 0
        input?.use {
            while (size < bytes.size) {
                val n = it.read(bytes, size, bytes.size - size)
                if (n <= 0) break
                size += n
            }
        } ?: throw Ps2Iso.Invalid("Cannot read CUE")
        if (size == bytes.size) throw Ps2Iso.Invalid("Oversized CUE")
        val lines = String(bytes, 0, size, Charsets.UTF_8).removePrefix("\uFEFF").lines().map { it.trim() }

        fun line(kind: String): String =
            lines.singleOrNull { it.substringBefore(' ').substringBefore('\t').equals(kind, true) }
                ?: throw Ps2Iso.Invalid("Use a single data track CUE or convert to CHD")

        val match = binary.matchEntire(line("FILE")) ?: throw Ps2Iso.Invalid("Expected a binary CUE track")
        val name =
            match.groupValues[1].ifEmpty { match.groupValues[2] }.substringAfterLast(
                '/',
            ).substringAfterLast('\\')
        if (!name.equals(sibling, true) || sibling.substringAfterLast('.').lowercase() !in setOf("bin", "img", "iso")) {
            throw Ps2Iso.Invalid("Missing matching CUE data file")
        }
        if (!index.matches(line("INDEX"))) throw Ps2Iso.Invalid("CUE track must start at zero")
        return track.matchEntire(line("TRACK"))?.groupValues?.get(1)
            ?: throw Ps2Iso.Invalid("Unsupported CUE track mode")
    }

    fun <T> inspect(
        primary: T,
        tracks: List<T>,
        name: (T) -> String,
        checksum: Boolean = false,
        open: (T) -> InputStream?,
    ): Pair<T, Ps2Iso.Disc> {
        val ext = name(primary).substringAfterLast('.').lowercase()
        if (ext !in Ps2DiscProbe.discExtensions) throw Ps2Iso.Invalid("Unsupported disc type")
        if (ext != "cue") return primary to Ps2Iso.inspect(open(primary), ext, checksum)
        val data = tracks.singleOrNull() ?: throw Ps2Iso.Invalid("Keep the matching BIN beside the CUE")
        val mode = dataMode(open(primary), name(data))
        return data to Ps2Iso.inspect(open(data), mode, checksum)
    }

    fun prepare(files: List<File>): Ps2Iso.Boot {
        val (disc, info) = inspect(files.first(), files.drop(1), { it.name }, checksum = true) { it.inputStream() }
        return Ps2Iso.Boot(info, disc)
    }
}

/** Reads the same BOOT2 executable identifier as the launch path. Consumes the input. */
object Ps2CheatDiscInspector {
    fun identify(
        input: InputStream,
        extension: String,
    ): String? = Ps2Iso.inspect(input, extension, checksum = true).crc
}
