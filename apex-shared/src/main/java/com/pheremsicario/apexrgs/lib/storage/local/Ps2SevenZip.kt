package com.pheremsicario.apexrgs.lib.storage.local

import com.pheremsicario.apexrgs.lib.library.Ps2Disc
import com.pheremsicario.apexrgs.lib.library.Ps2DiscProbe
import com.pheremsicario.apexrgs.lib.library.Ps2Image
import com.pheremsicario.apexrgs.lib.library.Ps2Iso
import org.apache.commons.compress.MemoryLimitException
import org.apache.commons.compress.PasswordRequiredException
import org.apache.commons.compress.archivers.sevenz.SevenZArchiveEntry
import org.apache.commons.compress.archivers.sevenz.SevenZFile
import java.io.DataInputStream
import java.io.File
import java.io.FileInputStream
import java.io.IOException
import java.io.InputStream
import java.util.zip.CRC32

/** Keep the archive URI in the library and give ARMSX2 a seekable disc at launch. */
internal class Ps2SevenZip(private val root: File) {
    private val cache = GameCache(root)

    fun inspect(
        uri: String,
        open: () -> InputStream?,
    ): Ps2Iso.Disc =
        withDisc(open) { archive, entries, revision ->
            val iso = entries.singleOrNull()?.takeIf { it.extension == "iso" }
            val disc = iso?.let { inspectIso(archive, it) }
            disc ?: Ps2Disc.prepare(stage(uri, archive, entries, revision)).disc
        }

    // Most discs can be identified without extracting the game during a scan.
    private fun inspectIso(
        archive: SevenZFile,
        iso: SevenZArchiveEntry,
    ): Ps2Iso.Disc? {
        val prefix = ByteArray(minOf(iso.size, 2L shl 20).toInt())
        var position = 0L
        return DataInputStream(archive.getInputStream(iso)).use { input ->
            // Keep early directory sectors for repeat reads. A late BOOT2 target only needs
            // its ELF header, so stream forward instead of caching an entire DVD during a scan.
            val image =
                Ps2Image(iso.size) { offset, count ->
                    val end = offset + count
                    val fillTo = minOf(end, prefix.size.toLong())
                    if (position < fillTo) {
                        input.readFully(prefix, position.toInt(), (fillTo - position).toInt())
                        position = fillTo
                    }
                    if (end <= prefix.size) {
                        prefix.copyOfRange(offset.toInt(), end.toInt())
                    } else {
                        if (offset < position) throw NeedsStaging()
                        if (offset > position) {
                            val scratch = ByteArray(64 * 1024)
                            while (position < offset) {
                                val chunk = minOf(offset - position, scratch.size.toLong()).toInt()
                                input.readFully(scratch, 0, chunk)
                                position += chunk
                            }
                        }
                        val bytes = ByteArray(count)
                        input.readFully(bytes)
                        position = end
                        bytes
                    }
                }
            try {
                Ps2Iso.inspect(image)
            } catch (_: NeedsStaging) {
                null
            }
        }
    }

    fun prepare(
        uri: String,
        open: () -> InputStream?,
    ): List<File> = withDisc(open) { archive, entries, revision -> stage(uri, archive, entries, revision) }

    private fun stage(
        uri: String,
        archive: SevenZFile,
        entries: List<SevenZArchiveEntry>,
        revision: Long,
    ): List<File> {
        val sources =
            entries.associateBy { entry ->
                val name = entry.path.substringAfterLast('/')
                RomSource(
                    "$uri\u0000${entry.name}\u0000${entry.crcValue}",
                    name,
                    entry.size,
                    revision,
                )
            }
        val ciso = sources.entries.singleOrNull()?.takeIf { it.value.extension == "ciso" }
        if (ciso != null) return cache.preparePs2Ciso(ciso.key) { archive.getInputStream(ciso.value) }
        return cache.prepare(sources.keys.toList()) { key ->
            archive.getInputStream(sources.entries.single { it.key.uri == key }.value)
        }
    }

    private val SevenZArchiveEntry.path: String
        get() = name?.replace('\\', '/') ?: throw Ps2Iso.Invalid("Unnamed 7z entry")

    private val SevenZArchiveEntry.extension: String get() = name.substringAfterLast('.', "").lowercase()

    private fun select(archive: SevenZFile): List<SevenZArchiveEntry> {
        val files = archive.entries.filterNot { it.isDirectory || it.isAntiItem }
        var remaining = 10L shl 30
        for (entry in files) {
            val path = entry.path
            if (path.startsWith('/') || ':' in path || '\u0000' in path || ".." in path.split('/')) {
                throw Ps2Iso.Invalid("Unsafe 7z path")
            }
            if (entry.size !in 0..remaining) throw Ps2Iso.Invalid("7z contents exceed 10 GiB")
            remaining -= entry.size
        }
        val images =
            files.filter {
                !it.path.substringAfterLast('/').startsWith("._") &&
                    (it.extension in Ps2DiscProbe.discExtensions || it.extension in setOf("bin", "img"))
            }
        if (images.isEmpty()) throw Ps2Iso.Invalid("No PS2 disc in 7z. Use ISO, CSO, CISO, ZSO, CHD or CUE + BIN.")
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
            data.path.substringBeforeLast('/', "") != cue.path.substringBeforeLast('/', "")
        ) {
            throw Ps2Iso.Invalid("Keep a single CUE and its data track together in the 7z")
        }
        return listOf(cue, data)
    }

    private fun <T> withDisc(
        open: () -> InputStream?,
        action: (SevenZFile, List<SevenZArchiveEntry>, Long) -> T,
    ): T =
        withSeekable(open() ?: throw Ps2Iso.Invalid("Cannot open 7z. Check folder access.")) { input ->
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
            } catch (e: PasswordRequiredException) {
                throw Ps2Iso.Invalid("Password-protected 7z. Extract the disc into the PS2 folder and rescan.")
            } catch (e: MemoryLimitException) {
                throw Ps2Iso.Invalid("7z needs too much memory. Extract the disc into the PS2 folder and rescan.")
            } catch (e: IOException) {
                throw Ps2Iso.Invalid("Cannot read 7z. Check the download and free space, or extract and rescan.")
            }
        }

    // Android document providers can return pipes, including FileInputStreams that cannot seek.
    // Keep local archives in place. Only spool a streamed document, once per scan or launch.
    private fun <T> withSeekable(
        input: InputStream,
        action: (FileInputStream) -> T,
    ): T =
        input.use { source ->
            if (source is FileInputStream && source.canSeek()) return@use action(source)
            if (!root.mkdirs() && !root.isDirectory) throw Ps2Iso.Invalid("Cannot create 7z cache")
            val temp = File.createTempFile("ps2-", ".7z", root)
            try {
                val limit = minOf(root.usableSpace, 11L shl 30)
                try {
                    temp.outputStream().use { SevenZipArchive.copyBounded(source, it, limit) }
                } catch (e: IOException) {
                    throw Ps2Iso.Invalid("Cannot copy 7z. Check free space or move it to a local PS2 folder.")
                }
                temp.inputStream().use(action)
            } finally {
                temp.delete()
            }
        }

    private fun FileInputStream.canSeek(): Boolean =
        try {
            channel.position() == 0L && channel.size() > 0
        } catch (_: IOException) {
            false
        }

    private class NeedsStaging : Exception()
}
