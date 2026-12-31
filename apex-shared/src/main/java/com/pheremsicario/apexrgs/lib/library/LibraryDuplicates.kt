package com.pheremsicario.apexrgs.lib.library

import com.pheremsicario.apexrgs.lib.library.db.entity.Game
import java.io.InputStream
import java.security.MessageDigest
import java.util.concurrent.CancellationException
import java.util.zip.ZipInputStream

/** Resolve alternate Android grants first, then compare likely cartridge copies across folders. */
internal object LibraryDuplicates {
    private const val MAX_BYTES = 128L * 1024 * 1024
    private val copySuffix = Regex("""\s*\(\d+\)$""")
    private val cartridges =
        setOf(
            SystemID.NES, SystemID.SNES, SystemID.GENESIS, SystemID.GB, SystemID.GBC,
            SystemID.GBA, SystemID.N64, SystemID.SMS, SystemID.GG, SystemID.ATARI2600,
            SystemID.ATARI7800, SystemID.LYNX, SystemID.NGP, SystemID.NGC, SystemID.WS, SystemID.WSC,
        ).mapTo(mutableSetOf()) { it.dbname }

    fun find(
        games: List<Game>,
        scanned: Set<String>,
        documentKey: (String) -> String,
        checkActive: () -> Unit,
        open: (Game) -> InputStream?,
    ): Map<Int, Int> {
        val preference =
            compareByDescending<Game> { it.fileUri in scanned }
                .thenByDescending { it.isFavorite }
                .thenByDescending { it.lastPlayedAt }
                .thenByDescending { it.customName != null || it.customCoverUri != null }
                .thenByDescending { it.fileUri.startsWith("file:") }
                .thenBy { it.id }
        val copies = mutableMapOf<Int, Int>()
        val distinct =
            games.groupBy { it.systemId to documentKey(it.fileUri) }.values.map { aliases ->
                val primary = aliases.minWithOrNull(preference)!!
                for (alias in aliases) if (alias.id != primary.id) copies[alias.id] = primary.id
                primary
            }

        // A matching title or numbered import is only a reason to compare, never proof.
        val candidates = distinct.filter { it.systemId in cartridges }
        val byName =
            candidates.groupBy {
                val stem = it.fileName.substringAfterLast('/').substringBeforeLast('.')
                it.systemId to stem.lowercase().replace(copySuffix, "")
            }
        val byTitle = candidates.groupBy { it.systemId to it.title.lowercase().replace(copySuffix, "") }
        val possible = (byName.values + byTitle.values).filter { it.size > 1 }.flatten().distinctBy { it.id }
        val primaryByHash = mutableMapOf<Pair<String, String>, Int>()
        for (game in possible.sortedWith(preference)) {
            checkActive()
            val hash =
                try {
                    open(game)?.use { fingerprint(it, checkActive) }
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    // A missing grant, short read or damaged ZIP must not hide a game.
                    null
                } ?: continue
            val primary = primaryByHash.getOrPut(game.systemId to hash) { game.id }
            if (game.id != primary) copies[game.id] = primary
        }
        // An alternate grant can itself point at a secondary copy.
        return copies.mapValues { (_, id) -> copies[id] ?: id }
    }

    private fun fingerprint(
        stream: InputStream,
        checkActive: () -> Unit,
    ): String? {
        val input = stream.buffered()
        input.mark(4)
        val zipped = input.read() == 0x50 && input.read() == 0x4b && input.read() == 3 && input.read() == 4
        input.reset()
        if (!zipped) return digest(input, checkActive)
        ZipInputStream(input).use { zip ->
            var entry = zip.nextEntry ?: return null
            while (entry.isDirectory) {
                checkActive()
                if (entry.size != 0L) return null
                entry = zip.nextEntry ?: return null
            }
            val result = digest(zip, checkActive) ?: return null
            return result.takeIf { zip.nextEntry == null }
        }
    }

    private fun digest(
        stream: InputStream,
        checkActive: () -> Unit,
    ): String? {
        val sha = MessageDigest.getInstance("SHA-256")
        val buffer = ByteArray(64 * 1024)
        var total = 0L
        while (true) {
            checkActive()
            val count = stream.read(buffer)
            if (count < 0) break
            total += count
            if (total > MAX_BYTES) return null
            sha.update(buffer, 0, count)
        }
        return if (total == 0L) null else sha.digest().joinToString()
    }
}
