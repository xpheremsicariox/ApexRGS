package com.pheremsicario.apexrgs.lib.storage.local

import com.pheremsicario.apexrgs.lib.library.Ps2Disc
import com.pheremsicario.apexrgs.lib.library.Ps2DiscProbe
import com.pheremsicario.apexrgs.lib.library.Ps2Image
import com.pheremsicario.apexrgs.lib.library.Ps2Iso
import org.apache.commons.compress.archivers.sevenz.SevenZArchiveEntry
import org.apache.commons.compress.archivers.sevenz.SevenZFile
import java.io.DataInputStream
import java.io.File
import java.io.FileInputStream
import java.io.IOException
import java.io.InputStream
import java.util.zip.CRC32

/** Keep the archive URI in the library and give ARMSX2 a seekable disc at launch. */
internal class Ps2SevenZip(root: File) {
    private val cache = GameCache(root)

    fun inspect(
        uri: String,
        open: () -> InputStream?,
    ): Ps2Iso.Disc {
        // Most ISO directory trees and boot headers are near the beginning. Read only
        // the requested prefix, reopening for staging if the disc requires a deeper seek.
        val disc =
            withDisc(open) { archive, entries, _ ->
                val iso = entries.singleOrNull()?.takeIf { it.extension == "iso" } ?: return@withDisc null
                val prefix = ByteArray(minOf(iso.size, 2L shl 20).toInt())
                var filled = 0
                DataInputStream(archive.getInputStream(iso)).use { input ->
                    val image =
                        Ps2Image(iso.size) { offset, count ->
                            if (offset + count > prefix.size) throw NeedsStaging()
                            val end = offset.toInt() + count
                            if (end > filled) {
                                input.readFully(prefix, filled, end - filled)
                                filled = end
                            }
                            prefix.copyOfRange(offset.toInt(), end)
                        }
                    try {
                        Ps2Iso.inspect(image)
                    } catch (_: NeedsStaging) {
                        null
                    }
                }
            }
        return disc ?: Ps2Disc.prepare(prepare(uri, open)).disc
    }

    fun prepare(
        uri: String,
        open: () -> InputStream?,
    ): List<File> =
        withDisc(open) { archive, entries, revision ->
            val sources =
                entries.associateBy { entry ->
                    val name = entry.name.substringAfterLast('/')
                    val target = if (entry.extension == "ciso") name.dropLast(4) + "cso" else name
                    RomSource(
                        "$uri\u0000${entry.name}\u0000${entry.crcValue}",
                        target,
                        entry.size,
                        revision,
                    )
                }
            cache.prepare(sources.keys.toList()) { key ->
                archive.getInputStream(sources.entries.single { it.key.uri == key }.value)
            }
        }

    private val SevenZArchiveEntry.extension: String get() = name.substringAfterLast('.', "").lowercase()

    private fun select(archive: SevenZFile): List<SevenZArchiveEntry> {
        val files = archive.entries.filterNot { it.isDirectory || it.isAntiItem }
        var remaining = 10L shl 30
        for (entry in files) {
            val path = entry.name ?: throw Ps2Iso.Invalid("Unnamed 7z entry")
            if (path.startsWith('/') || '\\' in path || ':' in path || '\u0000' in path || ".." in path.split('/')) {
                throw Ps2Iso.Invalid("Unsafe 7z path")
            }
            if (entry.size !in 0..remaining) throw Ps2Iso.Invalid("7z contents exceed 10 GiB")
            remaining -= entry.size
        }
        val images = files.filter { it.extension in Ps2DiscProbe.discExtensions || it.extension in setOf("bin", "img") }
        val cue = images.singleOrNull { it.extension == "cue" }
        val data = images.singleOrNull { it.extension != "cue" }
        if (data == null || data.size <= 0 || images.size != (if (cue == null) 1 else 2)) {
            throw Ps2Iso.Invalid("Use one PS2 disc per 7z archive")
        }
        if (cue == null) {
            if (data.extension !in Ps2DiscProbe.discExtensions) throw Ps2Iso.Invalid("Missing CUE in 7z")
            return listOf(data)
        }
        if (cue.size !in 1..65536L || data.extension !in setOf("bin", "img", "iso") ||
            data.name.substringBeforeLast('/', "") != cue.name.substringBeforeLast('/', "")
        ) {
            throw Ps2Iso.Invalid("Keep a single CUE and its data track together in the 7z")
        }
        return listOf(cue, data)
    }

    private fun <T> withDisc(
        open: () -> InputStream?,
        action: (SevenZFile, List<SevenZArchiveEntry>, Long) -> T,
    ): T =
        open().use { input ->
            if (input !is FileInputStream || input.channel.position() != 0L || input.channel.size() <= 0) {
                throw Ps2Iso.Invalid("Use a local, seekable 7z file")
            }
            try {
                // Some 7z writers store CRCs on folders only. The signature header includes
                // the next-header CRC and offset, so include it in the cache revision too.
                val prefix = ByteArray(minOf(input.channel.size(), 65536L).toInt())
                DataInputStream(input).readFully(prefix)
                input.channel.position(0)
                val revision = CRC32().apply { update(prefix) }.value
                SevenZFile.builder()
                    .setSeekableByteChannel(input.channel)
                    .setMaxMemoryLimitKb(68 * 1024)
                    .get().use { archive -> action(archive, select(archive), revision) }
            } catch (e: Ps2Iso.Invalid) {
                throw e
            } catch (e: IOException) {
                throw Ps2Iso.Invalid("Cannot read 7z. Check the archive, password protection and free space.")
            }
        }

    private class NeedsStaging : Exception()
}
