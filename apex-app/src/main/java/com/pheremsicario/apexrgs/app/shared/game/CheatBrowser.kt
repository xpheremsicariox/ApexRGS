package com.pheremsicario.apexrgs.app.shared.game

import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.InputStream
import java.util.Locale
import java.util.concurrent.TimeUnit

/**
 * Cheat Browser support: parsing libretro `.cht` catalog files and matching a
 * game to its file in the official libretro-database repository.
 *
 * Online catalog data comes from https://github.com/libretro/libretro-database
 * (`cht/` tree), licensed CC BY-SA 4.0. Files are fetched on demand for the
 * matched game only; only the filename indexes are packaged with the app.
 */
object CheatCatalogParser {
    private val entryLine = Regex("""cheat(\d+)_(desc|code)\s*=\s*(.*)""")

    fun parse(
        text: String,
        format: CheatFormat,
        source: String,
    ): List<CheatEntry> {
        if (text.length > MAX_FILE_CHARS) return emptyList()
        val names = mutableMapOf<Int, String>()
        val codes = mutableMapOf<Int, String>()
        text.lineSequence().forEach { line ->
            val match = entryLine.matchEntire(line.trim()) ?: return@forEach
            val index = match.groupValues[1].toIntOrNull() ?: return@forEach
            val value = unquote(match.groupValues[3].trim())
            if (match.groupValues[2] == "desc") names[index] = value else codes[index] = value
        }
        return codes.keys.sorted().mapNotNull { index ->
            val lines = format.normalizeCatalogCode(codes.getValue(index)) ?: return@mapNotNull null
            CheatEntry(
                name = cleanName(names[index], index),
                code = lines.joinToString("\n"),
                enabled = false,
                source = source,
            )
        }.take(CheatLibrary.MAX_ENTRIES)
    }

    private fun unquote(value: String): String {
        val unquoted =
            if (value.length >= 2 && value.first() == '"' && value.last() == '"') {
                value.substring(1, value.length - 1)
            } else {
                value
            }
        return unquoted.replace("\\\"", "\"").trim()
    }

    private fun cleanName(
        raw: String?,
        index: Int,
    ): String {
        val cleaned =
            raw.orEmpty()
                .replace("\\", " › ")
                .replace(Regex("\\s+"), " ")
                .trim(' ', '›')
        return cleaned.ifBlank { "Cheat ${index + 1}" }.take(CheatLibrary.MAX_NAME)
    }

    fun read(stream: InputStream): String? {
        val bytes = ByteArray(MAX_FILE_CHARS + 1)
        var size = 0
        while (size < bytes.size) {
            val count = stream.read(bytes, size, bytes.size - size)
            if (count < 0) return String(bytes, 0, size, Charsets.UTF_8)
            if (count == 0) return null
            size += count
        }
        return null
    }

    private const val MAX_FILE_CHARS = 2097152
}

object CheatMatcher {
    private val folders =
        mapOf(
            "nes" to "Nintendo - Nintendo Entertainment System",
            "snes" to "Nintendo - Super Nintendo Entertainment System",
            "gb" to "Nintendo - Game Boy",
            "gbc" to "Nintendo - Game Boy Color",
            "gba" to "Nintendo - Game Boy Advance",
            "n64" to "Nintendo - Nintendo 64",
            "nds" to "Nintendo - Nintendo DS",
            "psp" to "Sony - PlayStation Portable",
            "psx" to "Sony - PlayStation",
            "md" to "Sega - Mega Drive - Genesis",
            "scd" to "Sega - Mega-CD - Sega CD",
            "sms" to "Sega - Master System - Mark III",
            "gg" to "Sega - Game Gear",
        )

    fun pspMatches(
        index: List<String>,
        serial: String,
    ): List<String> {
        if (!Regex("[A-Z]{4}[0-9]{5}").matches(serial)) return emptyList()
        val token = "[${serial.take(4)}-${serial.drop(4)}]"
        return index.filter { token in it }
    }

    private val tags = Regex("""\(([^)]+)\)|\[([^]]+)]""")
    private val separators = Regex("""[^\p{L}\p{N}]""")
    private val regionTags =
        mapOf(
            "usa" to "usa", "u" to "usa", "europe" to "europe", "e" to "europe",
            "japan" to "japan", "j" to "japan", "world" to "world", "korea" to "korea",
            "france" to "france", "germany" to "germany", "spain" to "spain", "italy" to "italy",
            "australia" to "australia", "brazil" to "brazil",
        )

    private fun base(name: String) =
        name.substringBefore('(').substringBefore('[').lowercase(Locale.ROOT).replace(separators, "")

    private fun regionsOf(name: String) =
        tags.findAll(name.lowercase(Locale.ROOT))
            .flatMap { it.value.drop(1).dropLast(1).split(',') }
            .mapNotNull { regionTags[it.trim()] }.toSet()

    /** Only exact normalized titles. Never substitute a different known region or disc. */
    fun matches(
        index: List<String>,
        title: String,
        fileName: String,
    ): List<String> {
        val stem = fileName.substringBeforeLast('.', fileName).replace('_', ' ')
        val titles = setOf(base(stem), base(title)) - ""
        val regions = regionsOf(stem).ifEmpty { regionsOf(title) }
        val version = Regex("""(?i)\((?:rev|disc|disk|v)\s*[^)]+\)""")
        val versions = version.findAll(stem.lowercase(Locale.ROOT)).map { it.value }.toSet()
        return index.filter { name ->
            if (base(name) !in titles) return@filter false
            val other = regionsOf(name)
            val compatible = regions.isEmpty() || "world" in other || regions.intersect(other).isNotEmpty()
            compatible && version.findAll(name.lowercase(Locale.ROOT)).all { it.value in versions }
        }.sortedByDescending { it.startsWith(stem, ignoreCase = true) }
    }

    fun catalogUrl(
        systemId: String,
        name: String,
    ): String? {
        val folder = folderForSystem(systemId) ?: return null
        return "$BASE_URL${encodeSegment(folder)}/${encodeSegment("$name.cht")}"
    }

    private val suffixes =
        listOf(
            "",
            " (Action Replay)",
            " (Game Genie)",
            " (GameShark)",
            " (Code Breaker)",
            " (Pro Action Replay)",
            " (Game Genie) (Action Replay)",
        )

    private val regions =
        listOf(
            " (USA)",
            " (World)",
            " (USA, Europe)",
            " (Europe)",
            " (Japan)",
            " (USA) (Rev 1)",
            " (U)",
            " (E)",
            " (J)",
        )

    fun folderForSystem(systemId: String): String? = folders[systemId]

    /**
     * Candidate catalog file names, best match first. The game entity carries
     * no hash or serial, so matching uses the indexed title and file name,
     * then region variants of the bare title.
     */
    fun candidateNames(
        title: String,
        fileName: String,
        displayName: String? = null,
    ): List<String> {
        val exactBases =
            listOfNotNull(
                fileName.substringBeforeLast('.', fileName),
                title,
                displayName,
            ).flatMap { base -> listOf(base, base.replace('_', ' ')) }
                .map { it.trim() }
                .filter { it.isNotBlank() }
                .distinct()
        val bareTitles =
            exactBases.map { it.replace(Regex("\\s*\\([^)]*\\)\\s*$"), "").trim() }
                .filter { it.isNotBlank() }
                .distinct()
        val candidates = mutableListOf<String>()
        for (base in exactBases) {
            for (suffix in suffixes) candidates.add(base + suffix)
        }
        for (base in bareTitles) {
            for (region in regions) {
                for (suffix in suffixes) candidates.add(base + region + suffix)
            }
        }
        return candidates.distinct().take(MAX_CANDIDATES)
    }

    fun candidateUrls(
        systemId: String,
        title: String,
        fileName: String,
        displayName: String? = null,
    ): List<String> {
        val folder = folderForSystem(systemId) ?: return emptyList()
        return candidateNames(title, fileName, displayName).map { name ->
            "$BASE_URL${encodeSegment(folder)}/${encodeSegment("$name.cht")}"
        }
    }

    private fun encodeSegment(segment: String): String =
        buildString {
            for (byte in segment.toByteArray(Charsets.UTF_8)) {
                val char = byte.toInt().toChar()
                if ((byte >= 0 && char.isLetterOrDigit()) || char in "-._~") {
                    append(char)
                } else {
                    append('%')
                    append(String.format(Locale.ROOT, "%02X", byte.toInt() and 0xFF))
                }
            }
        }

    private const val REVISION = "75b018f679a938334ef4e3c4981e53ecfa6341fc"
    private const val BASE_URL = "https://raw.githubusercontent.com/libretro/libretro-database/$REVISION/cht/"
    private const val MAX_CANDIDATES = 80
}

/** Blocking on-demand fetch; call from a background dispatcher. */
class CheatFetcher(
    private val client: OkHttpClient =
        OkHttpClient.Builder()
            .connectTimeout(8, TimeUnit.SECONDS)
            .readTimeout(8, TimeUnit.SECONDS)
            .build(),
) {
    data class Result(val fileName: String, val text: String)

    /** Returns the first candidate that exists, or null when none match. */
    fun fetchFirst(urls: List<String>): Result? {
        for (url in urls) {
            val request = Request.Builder().url(url).header("User-Agent", "ApexRGS").build()
            val response =
                runCatching { client.newCall(request).execute() }.getOrNull() ?: continue
            response.use {
                if (!it.isSuccessful) return@use
                val text = it.body?.byteStream()?.let(CheatCatalogParser::read) ?: return@use
                if (text.contains("cheat0_") || text.contains("cheats =")) {
                    return Result(url.substringAfterLast('/'), text)
                }
            }
        }
        return null
    }
}
