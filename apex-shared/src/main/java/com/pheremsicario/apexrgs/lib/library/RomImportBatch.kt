package com.pheremsicario.apexrgs.lib.library

import com.pheremsicario.apexrgs.lib.storage.ArchiveSafety
import com.pheremsicario.apexrgs.lib.storage.ImportReport
import com.pheremsicario.apexrgs.lib.storage.local.SevenZipArchive
import java.io.Closeable
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.io.RandomAccessFile
import java.util.UUID
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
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

    private val keptNames = mutableListOf<String>()
    private val removedNames = mutableListOf<String>()
    private val blockedNames = mutableListOf<String>()

    /** Kept game files plus every unnecessary/harmful archive entry that was skipped. */
    val report: ImportReport
        get() = ImportReport(keptNames.toList(), removedNames.toList(), blockedNames.toList())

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
                // An arcade set stays zipped for the core, so scan inside it:
                // harmful/escaping entries are repacked out, never kept.
                if (arcade && extension == "zip") sanitizeArcadeZip(safeName)
            }
        }
        if (processed != reported) report()
        require(files.size > before) { "No supported game files" }
    }

    private enum class EntryKind { KEEP, UNNECESSARY, BLOCKED }

    // Extract only game files, never archive paths. Harmful or escaping
    // entries are blocked and reported, not fatal to the whole import.
    private fun classify(path: String): Pair<EntryKind, String?> {
        if (ArchiveSafety.hasUnsafePath(path)) return EntryKind.BLOCKED to null
        val parts = path.replace('\\', '/').split('/')
        if (parts.any { it.startsWith(".") || it == "__MACOSX" }) return EntryKind.UNNECESSARY to null
        if (ArchiveSafety.isHarmful(path)) return EntryKind.BLOCKED to null
        val name = RomImport.safeFileName(path)
        val extension = name.substringAfterLast('.').lowercase()
        if (extension in setOf("zip", "7z")) return EntryKind.UNNECESSARY to null
        val allowed = RomImport.isAllowed(system, name) || extension in ArchiveSafety.sidecarExtensions
        return if (allowed) EntryKind.KEEP to name else EntryKind.UNNECESSARY to null
    }

    /** Skip an ignored entry in small chunks so cancellation stays responsive. */
    private fun discard(
        source: InputStream,
        limit: Long,
    ): Long {
        val chunk = ByteArray(32 * 1024)
        var total = 0L
        while (true) {
            checkActive()
            val size = source.read(chunk)
            if (size < 0) return total
            if (size == 0) throw IOException("ROM read made no progress")
            total += size
            require(total <= limit)
            advance(processed + size)
        }
    }

    private fun unzip(input: InputStream) {
        ZipInputStream(input.buffered(buffer.size)).use { zip ->
            var remaining = MAX_EXPANDED
            var entries = 0
            while (true) {
                val entry = zip.nextEntry ?: break
                require(++entries <= MAX_ENTRIES)
                if (entry.isDirectory) continue
                val (kind, name) = classify(entry.name)
                val bomb =
                    entry.size > 0 &&
                        entry.compressedSize > 0 &&
                        ArchiveSafety.exceedsRatio(entry.size, entry.compressedSize)
                when {
                    bomb || kind == EntryKind.BLOCKED -> {
                        blockedNames += entry.name
                        remaining -= discard(zip, remaining)
                    }
                    kind == EntryKind.UNNECESSARY -> {
                        removedNames += entry.name
                        remaining -= discard(zip, remaining)
                    }
                    else -> {
                        val before = files.keys.toSet()
                        val staged = stage(name, zip, remaining)
                        remaining -= staged
                        // Sizes unknown in the local header are known once read:
                        // a bomb-shaped entry is pulled back out of staging.
                        if (entry.compressedSize > 0 &&
                            ArchiveSafety.exceedsRatio(staged, entry.compressedSize)
                        ) {
                            for (stagedName in files.keys - before) {
                                files.remove(stagedName)?.delete()
                                keptNames.remove(stagedName)
                            }
                            blockedNames += entry.name
                        }
                    }
                }
            }
        }
    }

    private fun un7z(
        input: InputStream,
        sourceSize: Long?,
        arcadeBase: String?,
    ) {
        begin(Phase.READING_7Z, sourceSize)
        var copied = 0L
        SevenZipArchive.withArchive(
            staging,
            input,
            sourceSize = sourceSize,
            onCopy = { bytes ->
                checkActive()
                copied = bytes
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
            // 7z gives no per-entry compressed size; guard the totals.
            val compressed = sourceSize ?: copied.takeIf { it > 0 }
            require(compressed == null || !ArchiveSafety.exceedsRatio(total, compressed)) {
                "Archive expands too much for its size"
            }
            begin(Phase.EXTRACTING_7Z, total)
            // Arcade cores expect a complete chip set in a single ZIP. Preserve already packaged sets.
            val repack =
                arcadeBase != null &&
                    entries.any {
                        !it.isDirectory && it.hasStream() && !it.name.endsWith(".zip", true)
                    }
            val output = if (repack) ZipOutputStream(output("$arcadeBase.zip").outputStream().buffered()) else null
            var repacked = 0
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
                    val symlink =
                        entry.hasWindowsAttributes &&
                            entry.windowsAttributes and WINDOWS_REPARSE_POINT != 0
                    if (arcadeBase == null) {
                        val (kind, name) =
                            if (symlink) EntryKind.BLOCKED to null else classify(entry.name)
                        when (kind) {
                            EntryKind.BLOCKED -> {
                                blockedNames += entry.name
                                require(discard(stream, entry.size) == entry.size)
                            }
                            EntryKind.UNNECESSARY -> {
                                removedNames += entry.name
                                require(discard(stream, entry.size) == entry.size)
                            }
                            EntryKind.KEEP ->
                                require(stage(name, stream, entry.size) == entry.size)
                        }
                        continue
                    }
                    val path = entry.name.replace('\\', '/')
                    val parts = path.split('/')
                    when {
                        symlink ||
                            ArchiveSafety.hasUnsafePath(path) ||
                            ArchiveSafety.isHarmful(path) -> {
                            blockedNames += entry.name
                            require(discard(stream, entry.size) == entry.size)
                        }
                        parts.any { it.startsWith(".") || it == "__MACOSX" } ||
                            (zip != null && path.endsWith(".zip", true)) -> {
                            removedNames += entry.name
                            require(discard(stream, entry.size) == entry.size)
                        }
                        zip == null ->
                            require(stage(RomImport.safeFileName(path), stream, entry.size) == entry.size)
                        else -> {
                            require(path.none { it.isISOControl() })
                            zip.putNextEntry(ZipEntry(path))
                            require(copy(stream, zip, entry.size) == entry.size)
                            zip.closeEntry()
                            repacked++
                        }
                    }
                }
            }
            if (repack) {
                if (repacked == 0) {
                    files.remove("$arcadeBase.zip")?.delete()
                } else {
                    keptNames += "$arcadeBase.zip"
                }
            }
        }
    }

    /** Repack an arcade ZIP without harmful/escaping entries; untouched sets keep their exact bytes. */
    private fun sanitizeArcadeZip(name: String) {
        val staged = files.getValue(name)
        val entries =
            ZipFile(staged).use { zip ->
                zip.entries().toList().filterNot { it.isDirectory }
            }
        require(entries.size <= MAX_ENTRIES)
        var expanded = 0L
        var compressed = 0L
        for (entry in entries) {
            if (entry.size > 0) expanded += entry.size
            if (entry.compressedSize > 0) compressed += entry.compressedSize
        }
        require(expanded <= MAX_EXPANDED)
        val blocked =
            entries.filter {
                ArchiveSafety.hasUnsafePath(it.name) || ArchiveSafety.isHarmful(it.name)
            }
        if (ArchiveSafety.exceedsRatio(expanded, compressed)) {
            blockedNames += entries.map { it.name }
            files.remove(name)?.delete()
            keptNames.remove(name)
            return
        }
        if (blocked.isEmpty()) return
        blockedNames += blocked.map { it.name }
        val kept = entries - blocked.toSet()
        if (kept.isEmpty()) {
            files.remove(name)?.delete()
            keptNames.remove(name)
            return
        }
        val replacement = File(staging, ".repack-" + UUID.randomUUID())
        ZipFile(staged).use { zip ->
            ZipOutputStream(replacement.outputStream().buffered()).use { output ->
                for (entry in kept) {
                    checkActive()
                    output.putNextEntry(ZipEntry(entry.name.replace('\\', '/')))
                    zip.getInputStream(entry).use { copy(it, output, MAX_EXPANDED) }
                    output.closeEntry()
                }
            }
        }
        check(replacement.renameTo(staged)) { "Cannot clean arcade set" }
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
        val before = files.keys.toSet()
        val file = name?.let(::output)
        val total = file?.outputStream()?.buffered(buffer.size).use { sink -> copy(source, sink, limit) }
        if (file != null) {
            require(total > 0)
            if (playStation && file.extension.equals("raw", true)) normalizeRaw(file)
            keptNames += files.keys - before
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
        const val WINDOWS_REPARSE_POINT = 0x400
    }
}
