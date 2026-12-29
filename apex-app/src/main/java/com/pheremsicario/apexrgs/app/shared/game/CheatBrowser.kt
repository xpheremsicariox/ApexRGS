package com.pheremsicario.apexrgs.app.shared.game

import com.pheremsicario.apexrgs.lib.core.Ps2Extras
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.InputStream
import java.util.Locale
import java.util.concurrent.TimeUnit

/**
 * Cheat Browser support: parsing libretro `.cht` catalog files and matching a
 * game to its file in the official libretro-database repository.
 *
 * Non-PS2 catalog data comes from https://github.com/libretro/libretro-database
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
        if (format == CheatFormat.PS2) {
            // Never split a multi-line conditional or accept a partially parsed patch group.
            return runCatching {
                Ps2Extras.parse(text.removePrefix("\uFEFF")).map { group ->
                    CheatEntry(group.name, group.lines.joinToString("\n"), source = source)
                }
            }.getOrDefault(emptyList())
        }
        if (format == CheatFormat.DREAMCAST) return dreamcast(text, source)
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

    // RetroArch handler 1 stores typed fields instead of a core code string. Keep only
    // complete groups of direct writes. Never reinterpret conditional or repeated actions.
    private val dcField = Regex("""cheat(\d+)_(\w+)\s*=\s*(.*)""")
    private val continued = Regex("""\s*\(Continued\)$""", RegexOption.IGNORE_CASE)

    private fun dreamcast(
        text: String,
        source: String,
    ): List<CheatEntry> {
        val fields = sortedMapOf<Int, MutableMap<String, String>>()
        for (line in text.lineSequence()) {
            val match = dcField.matchEntire(line.trim()) ?: continue
            val index = match.groupValues[1].toIntOrNull() ?: continue
            if (index !in 0 until CheatLibrary.MAX_ENTRIES) return emptyList()
            val key = match.groupValues[2]
            if (key.startsWith("rumble")) continue
            val value = unquote(match.groupValues[3].trim())
            fields.getOrPut(index) { mutableMapOf() }[key] = value
        }
        val entries = mutableListOf<CheatEntry>()
        val lines = mutableListOf<String>()
        var name = ""
        var valid = false
        var previous = -1

        fun finish() {
            val code = lines.joinToString("\n")
            if (valid && lines.isNotEmpty() && code.length <= CheatFormat.MAX_CATALOG_CODE_LENGTH &&
                lines.size <= CheatFormat.MAX_CATALOG_LINES
            ) {
                entries.add(CheatEntry(name, code, source = source))
            }
            lines.clear()
        }
        for ((index, row) in fields) {
            val description = row["desc"].orEmpty()
            val title = cleanName(description.replace(continued, ""), index)
            if (continued.containsMatchIn(description)) {
                if (name != title || previous + 1 != index) valid = false
            } else {
                finish()
                name = title
                valid = description.isNotBlank() && !title.contains("replace ", ignoreCase = true)
            }
            previous = index
            val code = dreamcastCode(row)
            if (code == null) valid = false else lines.add(code)
        }
        finish()
        return entries
    }

    private fun dreamcastCode(row: Map<String, String>): String? {
        if (row["handler"] != "1" || row["cheat_type"] != "1" || row["big_endian"] != "false" ||
            row["repeat_count"] != "1" || row["address_bit_position"] != "0"
        ) {
            return null
        }
        val width =
            when (row["memory_search_size"]) {
                "3" -> 1
                "4" -> 2
                "5" -> 4
                else -> return null
            }
        val offset = row["address"]?.toIntOrNull() ?: return null
        val value = row["value"]?.toLongOrNull() ?: return null
        if (offset !in 0..(0x1000000 - width) || offset % width != 0) return null
        if (value < 0 || value >= (1L shl (8 * width))) return null
        return "%d:%06X:%0${width * 2}X".format(Locale.ROOT, width, offset, value)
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
    // Pinned alongside tools/index-ps2-cheats.py. Never guess PS2 patches from a title.
    private const val PS2_MAIN = "xs1l3n7x/pcsx2_cheats_collection/6cb57b55939f47dd91a157bfb6cdc7fd157a780c"
    private const val PS2_EU = "complicatiion/pcsx2_europe_cheats_collection/9886a7a771e38d7ba65cf5826544ddc846d78b55"
    private const val EUROPE = " (Europe)"
    private val ps2Name = Regex("(?:[A-Z]{4}-[0-9]{5}_)?([A-F0-9]{8})")

    fun ps2Matches(
        names: List<String>,
        crc: String,
    ): List<String> = names.filter { ps2Name.matchEntire(it.removeSuffix(EUROPE))?.groupValues?.get(1) == crc }

    private val folders =
        mapOf(
            "nes" to "Nintendo - Nintendo Entertainment System",
            "snes" to "Nintendo - Super Nintendo Entertainment System",
            "gb" to "Nintendo - Game Boy",
            "gbc" to "Nintendo - Game Boy Color",
            "gba" to "Nintendo - Game Boy Advance",
            "n64" to "Nintendo - Nintendo 64",
            "nds" to "Nintendo - Nintendo DS",
            "dreamcast" to "Sega - Dreamcast",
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
            "us" to "usa", "eu" to "europe", "jp" to "japan",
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
        if (systemId == "ps2_disc") {
            val stem = name.removeSuffix(EUROPE)
            if (!ps2Name.matches(stem)) return null
            val source = if (name.endsWith(EUROPE)) PS2_EU else PS2_MAIN
            return "https://raw.githubusercontent.com/$source/cheats/$stem.pnach"
        }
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
                if (url.endsWith(".pnach") || text.contains("cheat0_") || text.contains("cheats =")) {
                    return Result(url.substringAfterLast('/'), text)
                }
            }
        }
        return null
    }
}
