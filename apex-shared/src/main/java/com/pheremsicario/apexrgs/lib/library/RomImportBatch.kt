package com.pheremsicario.apexrgs.lib.library

import com.pheremsicario.apexrgs.lib.storage.local.SevenZipArchive
import java.io.Closeable
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.io.RandomAccessFile
import java.util.UUID
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/** Stage the selection off the scanner's path until the user approves any replacements. */
class RomImportBatch(
    private val system: GameSystem,
    private val root: File,
    private val onProgress: (Progress) -> Unit = {},
    private val checkActive: () -> Unit = {},
) : Closeable {
    enum class Phase { COPYING, READING_7Z, EXTRACTING_ZIP, EXTRACTING_7Z }

    data class Progress(
        val phase: Phase,
        val bytes: Long,
        val total: Long?,
    )

    private var phase = Phase.COPYING
    private var expected: Long? = null
    private var processed = 0L
    private var reported = 0L

    private fun begin(
        step: Phase,
        size: Long? = null,
    ) {
        phase = step
        expected = size?.takeIf { it > 0 }
        processed = 0L
        report()
    }

    private fun report() {
        reported = processed
        onProgress(Progress(phase, processed, expected))
        checkActive()
    }

    private fun advance(bytes: Long) {
        processed = bytes
        if (processed - reported >= 256 * 1024) report()
    }

    private val directory = File(root, SystemFolders.folderName(system.id))
    private val staging = File(directory, ".import-" + UUID.randomUUID())
    private val files = linkedMapOf<String, File>()
    private val playStation = RomFamily.forSystem(system.id) == RomFamily.PLAYSTATION
    private val buffer = ByteArray(128 * 1024)
    private var keepBackups = false

    init {
        require(RomImport.ownsFile(root, directory))
        if (!staging.mkdirs()) throw IOException("Could not stage ROM import")
    }

    val conflicts: List<String>
        get() = files.keys.filter { File(directory, it).exists() }

    fun add(
        name: String,
        source: InputStream,
        sourceSize: Long? = null,
    ) {
        val safeName = RomImport.safeFileName(name)
        require(RomImport.isAllowed(system, safeName))
        val extension = safeName.substringAfterLast('.').lowercase()
        val before = files.size
        val arcade = system.id == SystemID.FBNEO || system.id == SystemID.MAME2003PLUS
        when {
            extension == "7z" -> un7z(source, sourceSize, safeName.substringBeforeLast('.').takeIf { arcade })
            extension == "zip" && !arcade -> {
                // Streaming ZIP entries may have no declared size. Count actual unpacked bytes.
                begin(Phase.EXTRACTING_ZIP)
                unzip(source)
            }
            else -> {
                begin(Phase.COPYING, sourceSize)
                stage(safeName, source, if (arcade && extension == "zip") MAX_EXPANDED else Long.MAX_VALUE)
            }
        }
        if (processed != reported) report()
        require(files.size > before) { "No supported game files" }
    }

    // Extract only game files, never archive paths. Reject ambiguous flattened tracks.
    private fun gameEntry(path: String): String? {
        val parts = path.replace('\\', '/').split('/')
        require(!path.startsWith('/') && ".." !in parts)
        if (parts.any { it.startsWith(".") || it == "__MACOSX" }) return null
        val name = RomImport.safeFileName(path)
        if (name.substringAfterLast('.').lowercase() in setOf("zip", "7z")) return null
        return name.takeIf { RomImport.isAllowed(system, it) }
    }

    private fun unzip(input: InputStream) {
        ZipInputStream(input.buffered(buffer.size)).use { zip ->
            var remaining = MAX_EXPANDED
            var entries = 0
            while (true) {
                val entry = zip.nextEntry ?: break
                require(++entries <= MAX_ENTRIES)
                val name = if (entry.isDirectory) null else gameEntry(entry.name)
                // Consume ignored entries under the same limit, including unknown-size streams.
                remaining -= stage(name, zip, remaining)
            }
        }
    }

    private fun un7z(
        input: InputStream,
        sourceSize: Long?,
        arcadeBase: String?,
    ) {
        begin(Phase.READING_7Z, sourceSize)
        SevenZipArchive.withArchive(
            staging,
            input,
            sourceSize = sourceSize,
            onCopy = { bytes ->
                checkActive()
                advance(bytes)
            },
        ) { archive ->
            val entries = archive.entries.toList()
            require(entries.size in 1..MAX_ENTRIES)
            var total = 0L
            for (entry in entries) {
                require(entry.size in 0..(MAX_EXPANDED - total))
                total += entry.size
            }
            begin(Phase.EXTRACTING_7Z, total)
            // Arcade cores expect a complete chip set in a single ZIP. Preserve already packaged sets.
            val repack =
                arcadeBase != null &&
                    entries.any {
                        !it.isDirectory && it.hasStream() && !it.name.endsWith(".zip", true)
                    }
            val output = if (repack) ZipOutputStream(output("$arcadeBase.zip").outputStream().buffered()) else null
            // Read in archive order so solid blocks only need to be decompressed once.
            val stream =
                object : InputStream() {
                    override fun read(): Int = archive.read()

                    override fun read(
                        b: ByteArray,
                        off: Int,
                        len: Int,
                    ): Int = archive.read(b, off, len)
                }
            output.use { zip ->
                while (true) {
                    checkActive()
                    val entry = archive.nextEntry ?: break
                    if (entry.isDirectory || !entry.hasStream()) continue
                    if (arcadeBase == null) {
                        require(stage(gameEntry(entry.name), stream, entry.size) == entry.size)
                        continue
                    }
                    val path = entry.name.replace('\\', '/')
                    require(entry.size > 0)
                    require(!path.startsWith('/') && ".." !in path.split('/') && path.none { it.isISOControl() })
                    if (zip == null) {
                        require(stage(RomImport.safeFileName(path), stream, entry.size) == entry.size)
                    } else {
                        require(!path.endsWith(".zip", true))
                        zip.putNextEntry(ZipEntry(path))
                        require(copy(stream, zip, entry.size) == entry.size)
                        zip.closeEntry()
                    }
                }
            }
        }
    }

    private fun output(name: String): File {
        require(name.isNotBlank() && !name.startsWith('.') && name.none { it.isISOControl() || it == '"' })
        require(files.keys.none { it.equals(name, ignoreCase = true) })
        return File(staging, name).also { files[name] = it }
    }

    private fun stage(
        name: String?,
        source: InputStream,
        limit: Long,
    ): Long {
        val file = name?.let(::output)
        val total = file?.outputStream()?.buffered(buffer.size).use { sink -> copy(source, sink, limit) }
        if (file != null) {
            require(total > 0)
            if (playStation && file.extension.equals("raw", true)) normalizeRaw(file)
        }
        return total
    }

    private fun copy(
        source: InputStream,
        sink: OutputStream?,
        limit: Long,
    ): Long {
        var total = 0L
        while (true) {
            checkActive()
            val size = source.read(buffer)
            if (size < 0) return total
            if (size == 0) throw IOException("ROM read made no progress")
            total += size
            require(total <= limit)
            sink?.write(buffer, 0, size)
            advance(processed + size)
        }
    }

    /** Only accept ISO9660 data sectors. A raw CD track needs a cue for the existing disc reader. */
    private fun normalizeRaw(file: File) {
        val base = file.nameWithoutExtension
        val mode =
            RandomAccessFile(file, "r").use { image ->
                fun matches(
                    sector: Int,
                    offset: Int,
                ): Boolean {
                    if (image.length() % sector != 0L || image.length() < 17L * sector) return false
                    image.seek(16L * sector + offset)
                    val header = ByteArray(7)
                    image.readFully(header)
                    return header.contentEquals(byteArrayOf(1, 67, 68, 48, 48, 49, 1))
                }
                when {
                    matches(2048, 0) -> null
                    system.id == SystemID.PSP -> throw IOException("PSP needs 2048-byte sectors")
                    matches(2352, 16) -> "MODE1/2352"
                    matches(2352, 24) -> "MODE2/2352"
                    else -> throw IOException("Unknown raw disc layout")
                }
            }
        files.remove(file.name)
        val image = output(if (mode == null) "$base.iso" else "$base.bin")
        if (!file.renameTo(image)) throw IOException("Cannot prepare disc")
        if (mode != null) {
            output("$base.cue").writeText("FILE \"${image.name}\" BINARY\n  TRACK 01 $mode\n    INDEX 01 00:00:00\n")
        }
    }

    /** Refuse any new collision after confirmation. Roll back a failed multi-file install. */
    fun install(approved: Set<String> = emptySet()) =
        synchronized(RomImport) {
            require(files.isNotEmpty() && conflicts.toSet() == approved)
            val backups = mutableMapOf<File, File>()
            val published = mutableListOf<File>()
            try {
                for ((name, staged) in files) {
                    val target = File(directory, name)
                    require(RomImport.ownsFile(directory, target))
                    if (target.exists()) {
                        require(name in approved && target.isFile)
                        val backup = File(staging, ".previous-" + backups.size)
                        if (!target.renameTo(backup)) throw IOException("Cannot back up game")
                        backups[target] = backup
                    }
                    if (!staged.renameTo(target)) throw IOException("Cannot install game")
                    published += target
                }
            } catch (e: Exception) {
                for (target in published) target.delete()
                for ((target, backup) in backups) {
                    if (!backup.renameTo(target)) keepBackups = true
                }
                throw e
            }
        }

    override fun close() {
        if (!keepBackups) staging.deleteRecursively()
    }

    private companion object {
        const val MAX_ENTRIES = 512
        const val MAX_EXPANDED = 16L * 1024 * 1024 * 1024
    }
}
