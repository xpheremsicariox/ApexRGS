package com.pheremsicario.apexrgs.lib.library

import java.io.File
import java.io.InputStream

/** Only direct, verified sibling images may become entries in the engine's private playlist. */
internal object Ps2Playlist {
    fun names(input: InputStream?): List<String> {
        val bytes = ByteArray(16385)
        val size =
            input?.use { stream ->
                var count = 0
                while (count < bytes.size) {
                    val n = stream.read(bytes, count, bytes.size - count)
                    if (n <= 0) break
                    count += n
                }
                count
            } ?: throw Ps2Iso.Invalid("Cannot open PS2 playlist")
        if (size == bytes.size) throw Ps2Iso.Invalid("PS2 playlist too large")
        val names =
            String(bytes, 0, size, Charsets.UTF_8).removePrefix("\uFEFF").lines()
                .map { it.trim() }.filter { it.isNotEmpty() && !it.startsWith('#') }
        if (names.size !in 2..8 || names.distinctBy { it.lowercase() }.size != names.size ||
            names.any { name ->
                name.any { it < ' ' || it in "/\\:" } ||
                    name.substringAfterLast('.').lowercase() !in setOf("iso", "cso", "zso", "chd")
            }
        ) {
            throw Ps2Iso.Invalid("Use 2–8 distinct ISO, CSO, ZSO or CHD filenames beside the M3U")
        }
        return names
    }

    fun <T> order(
        names: List<String>,
        files: List<T>,
        name: (T) -> String,
    ): List<T> =
        names.map { item ->
            files.singleOrNull { name(it).equals(item, true) }
                ?: throw Ps2Iso.Invalid("Missing or ambiguous PS2 playlist disc: $item")
        }

    fun prepare(
        files: List<File>,
        root: File,
    ): Ps2Iso.Boot {
        val discs = order(names(files.first().inputStream()), files.drop(1)) { it.name }
        val entries =
            discs.map { file ->
                if (file.absolutePath.any { it < ' ' }) throw Ps2Iso.Invalid("Invalid disc filename")
                Ps2Disc.prepare(listOf(file))
            }
        val playlist = File(root, "session.m3u")
        root.mkdirs()
        playlist.writeText(discs.joinToString("\n") { it.absolutePath })
        return Ps2Iso.Boot(entries.first().disc, playlist, entries.map { it.disc })
    }
}
