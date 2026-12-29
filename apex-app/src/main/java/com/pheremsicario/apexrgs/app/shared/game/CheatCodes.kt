package com.pheremsicario.apexrgs.app.shared.game

import android.content.SharedPreferences
import androidx.core.content.edit
import com.pheremsicario.apexrgs.lib.core.Ps2Extras
import com.pheremsicario.apexrgs.lib.library.db.entity.Game
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale

enum class CheatFormat(val hint: String, private val pattern: Regex) {
    NES("Game Genie", Regex("[APZLGITYEOXUKSVN]{6}([APZLGITYEOXUKSVN]{2})?")),
    SNES("Game Genie / Pro Action Replay", Regex("[0-9A-F]{4}-?[0-9A-F]{4}|[0-9A-F]{6}:[0-9A-F]{2}")),
    GB("Game Genie / GameShark", Regex("[0-9A-F]{3}-[0-9A-F]{3}(-[0-9A-F]{3})?|[0-9A-F]{8}")),
    GBA("GameShark / CodeBreaker", Regex("[0-9A-F]{8} [0-9A-F]{4}([0-9A-F]{4})?")),
    DREAMCAST(
        "Dreamcast • RetroArch .cht",
        Regex("1:[0-9A-F]{6}:[0-9A-F]{2}|2:[0-9A-F]{5}[02468ACE]:[0-9A-F]{4}|4:[0-9A-F]{5}[048C]:[0-9A-F]{8}"),
    ),
    GAMECUBE("Action Replay / Gecko", Regex("(?i)[0-9a-f]{8} [0-9a-f]{8}")),
    PS2("PNACH", Ps2Extras.patchPattern),
    PSP("CWCheat — 0x00000000 0x00000000", Regex("0X[0-9A-F]{8} 0X[0-9A-F]{8}")),
    PSX("GameShark / Action Replay — 80012345 0001", Regex("[0-9A-F]{8} [0-9A-F]{4}")),
    GENESIS(
        "Game Genie / Action Replay — AAAA-AAAA / FFFFFF:0001",
        Regex("[ABCDEFGHJKLMNPRSTVWXYZ0123456789]{4}-[ABCDEFGHJKLMNPRSTVWXYZ0123456789]{4}|[0-9A-F]{6}:[0-9A-F]{4}"),
    ),
    SMS(
        "Action Replay / Game Genie — 00C3-181F / XXX-XXX-XXX",
        Regex("[0-9A-F]{4}-[0-9A-F]{4}|[0-9A-F]{3}-[0-9A-F]{3}(-[0-9A-F]{3})?"),
    ),
    N64("GameShark — 80012345 0001", Regex("[0-9A-F]{8} [0-9A-F]{4}")),
    NDS("Action Replay — 02012345 00000001", Regex("[0-9A-F]{8} [0-9A-F]{8}")),
    ;

    // Keep existing PS2 packs usable at their original size limits.
    val activeCharLimit get() = if (this == PS2) Ps2Extras.MAX_IMPORT else CheatLibrary.MAX_ACTIVE_CHARS
    val enabledLimit get() = if (this == PS2) Ps2Extras.MAX_GROUPS else CheatLibrary.MAX_ENABLED

    fun parseEntry(code: String): List<String>? =
        if (this == PS2) {
            parse(code, Ps2Extras.MAX_IMPORT, Int.MAX_VALUE)
        } else {
            parse(code, MAX_CATALOG_CODE_LENGTH, MAX_CATALOG_LINES)
        }

    fun parse(
        text: String,
        maxLength: Int = MAX_LENGTH,
        maxCodes: Int = MAX_CODES,
    ): List<String>? {
        if (text.length > maxLength) return null
        if (this == PS2 || this == GAMECUBE) {
            val lines = text.lines().map { it.trim() }.filter { it.isNotEmpty() }
            return lines.takeIf { it.size <= maxCodes && it.all(pattern::matches) }
        }
        val codes =
            text.lines()
                .map { it.trim().uppercase(Locale.ROOT).replace(Regex("[ \\t]+"), " ") }
                .filter { it.isNotBlank() }
        return codes.takeIf { it.size <= maxCodes && it.all(pattern::matches) }
    }

    /**
     * Normalizes a libretro `.cht` code value into stored lines.
     * Catalog codes join parts with `+` (older N64 files use `;`), and some
     * systems store address and value as separate `+`-joined tokens.
     */
    fun normalizeCatalogCode(raw: String): List<String>? {
        if (this == PSP) {
            if (raw.length > MAX_CATALOG_CODE_LENGTH * 2) return null
            val lines = raw.trim().split(Regex("""[+\s]+""")).filterNot { it.equals("_L", true) }
            if (lines.isEmpty() || lines.size % 2 != 0) return null
            val pairs = lines.chunked(2).joinToString("\n") { it.joinToString(" ") }
            val parsed = parse(pairs, MAX_CATALOG_CODE_LENGTH, MAX_CATALOG_LINES) ?: return null
            // The catalog uses all-zero entries as visual headings and instructions.
            return parsed.takeUnless { it.all { line -> line == "0X00000000 0X00000000" } }
        }
        val tokens =
            raw.split('+', ';')
                .map { it.trim().uppercase(Locale.ROOT).replace(Regex("[ \\t]+"), " ") }
                .filter { it.isNotBlank() }
        if (tokens.isEmpty() || tokens.any { '?' in it }) return null
        val lines =
            when (this) {
                PSX, N64 -> pairTokens(tokens, setOf(4))
                GBA -> pairTokens(tokens, setOf(4, 8))
                NDS -> pairTokens(tokens, setOf(8))
                else -> tokens
            } ?: return null
        return parse(lines.joinToString("\n"), MAX_CATALOG_CODE_LENGTH, MAX_CATALOG_LINES)
    }

    private fun pairTokens(
        tokens: List<String>,
        valueLengths: Set<Int>,
    ): List<String>? {
        if (tokens.all { ' ' in it }) return tokens
        if (tokens.any { ' ' in it } || tokens.size % 2 != 0) return null
        val lines = mutableListOf<String>()
        for (index in tokens.indices step 2) {
            val address = tokens[index]
            val value = tokens[index + 1]
            if (address.length != 8 || value.length !in valueLengths) return null
            lines.add("$address $value")
        }
        return lines
    }

    /** Converts stored lines into the single string handed to the core. */
    fun toCoreCode(lines: List<String>): String =
        if (this == PS2) {
            lines.joinToString("\n")
        } else if (this == PSP) {
            lines.joinToString("+").replace("0X", "0x")
        } else if (this == GBA) {
            // mGBA catalog codes are plus-joined address/value tokens.
            lines.flatMap { it.split(' ') }.joinToString("+")
        } else {
            lines.joinToString("+")
        }

    companion object {
        const val MAX_LENGTH = 1024
        const val MAX_CODES = 32
        const val MAX_CATALOG_CODE_LENGTH = 8192
        const val MAX_CATALOG_LINES = 512

        fun hasBrowser(system: String) = forSystem(system) != null

        fun forSystem(system: String) =
            when (system) {
                "gc" -> GAMECUBE
                "nes" -> NES
                "snes" -> SNES
                "gb", "gbc" -> GB
                "gba" -> GBA
                "dreamcast" -> DREAMCAST
                "ps2_disc" -> PS2
                "psp" -> PSP
                "psx" -> PSX
                "md", "scd" -> GENESIS
                "sms", "gg" -> SMS
                "n64" -> N64
                "nds" -> NDS
                else -> null
            }
    }
}

data class CheatEntry(
    val name: String,
    val code: String,
    val enabled: Boolean = false,
    val favorite: Boolean = false,
    val source: String = SOURCE_MANUAL,
) {
    companion object {
        const val SOURCE_MANUAL = "manual"
        const val SOURCE_LIBRETRO = "libretro"
        const val SOURCE_DOLPHIN = "dolphin"
        const val SOURCE_PCSX2 = "pcsx2"
        const val SOURCE_IMPORT = "import"
    }
}

data class CheatLibrary(
    val enabled: Boolean = false,
    val entries: List<CheatEntry> = emptyList(),
) {
    fun isValid(format: CheatFormat): Boolean {
        if (entries.size > MAX_ENTRIES) return false
        if (entries.any { it.name.isBlank() || it.name.length > MAX_NAME }) return false
        val parsed =
            entries.map {
                format.parseEntry(it.code)
                    ?: return false
            }
        if (parsed.any { it.isEmpty() }) return false
        val active = entries.filter { it.enabled }
        if (active.size > format.enabledLimit) return false
        return active.sumOf { it.code.length } <= format.activeCharLimit
    }

    fun active(format: CheatFormat): List<String> {
        if (!enabled || !isValid(format)) return emptyList()
        return entries.filter { it.enabled }.map { entry ->
            val lines =
                checkNotNull(
                    format.parseEntry(entry.code),
                )
            format.toCoreCode(lines)
        }
    }

    /** Adds catalog entries, keeping existing enabled/favorite state on duplicates. */
    fun merge(incoming: List<CheatEntry>): CheatLibrary {
        val known = entries.map { it.name.lowercase(Locale.ROOT) to it.code }.toMutableSet()
        val merged = entries.toMutableList()
        for (entry in incoming) {
            if (merged.size >= MAX_ENTRIES) break
            if (known.add(entry.name.lowercase(Locale.ROOT) to entry.code)) {
                merged.add(entry.copy(enabled = false))
            }
        }
        return copy(entries = merged)
    }

    /** Enables the given entry indexes in order, up to the active-cheat cap. */
    fun enableIndexes(
        indexes: Iterable<Int>,
        limit: Int = MAX_ENABLED,
    ): CheatLibrary {
        var budget = limit - entries.count { it.enabled }
        if (budget <= 0) return this
        val wanted = indexes.toSet()
        val updated =
            entries.mapIndexed { index, entry ->
                if (index in wanted && !entry.enabled && budget > 0) {
                    budget--
                    entry.copy(enabled = true)
                } else {
                    entry
                }
            }
        return copy(enabled = true, entries = updated)
    }

    fun disableAll(): CheatLibrary = copy(entries = entries.map { it.copy(enabled = false) })

    companion object {
        const val MAX_NAME = 160
        const val MAX_ENTRIES = 1000
        const val MAX_ENABLED = 32
        const val MAX_ACTIVE_CHARS = 16384

        fun migratePs2(
            pack: String,
            selected: Set<String>,
        ): CheatLibrary {
            if (pack.isEmpty()) return CheatLibrary()
            val groups = runCatching { Ps2Extras.parse(pack, mergeRepeatedNames = true) }.getOrDefault(emptyList())
            val entries =
                groups.map {
                    CheatEntry(
                        it.name,
                        it.lines.joinToString("\n"),
                        enabled = it.name in selected,
                        source = CheatEntry.SOURCE_IMPORT,
                    )
                }
            return CheatLibrary(entries.any { it.enabled }, entries)
        }

        fun migrate(
            format: CheatFormat,
            text: String,
            enabled: Boolean,
        ): CheatLibrary {
            val lines = format.parse(text).orEmpty()
            return CheatLibrary(
                enabled,
                lines.mapIndexed { index, line -> CheatEntry("Cheat ${index + 1}", line, true) },
            )
        }
    }
}

class CheatCodes(
    private val preferences: SharedPreferences,
    game: Game,
    val pspId: String? = null,
    val ps2Crc: String? = null,
    val gameCubeId: String? = null,
) {
    private val key =
        when (game.systemId) {
            "ps2_disc" -> {
                require(requireNotNull(ps2Crc).matches(Regex("[0-9A-F]{8}")))
                "cheats_ps2_disc_$ps2Crc"
            }
            "gc" -> "cheats_gc_${game.fileUri}_${requireNotNull(gameCubeId)}"
            "psp" -> "cheats_psp_${game.fileUri}_${requireNotNull(pspId)}"
            else -> "cheats_${game.systemId}_${game.fileUri}"
        }
    private val enabledKey = "enabled_$key"
    private val libraryKey = "library_v2_$key"
    private val format = CheatFormat.forSystem(game.systemId)

    fun load(): CheatLibrary {
        val currentFormat = format ?: return CheatLibrary()
        val stored = preferences.getString(libraryKey, null)
        if (stored == null) {
            if (currentFormat == CheatFormat.PS2) {
                val crc = requireNotNull(ps2Crc)
                return CheatLibrary.migratePs2(
                    preferences.getString(Ps2Extras.codeKey(crc), null).orEmpty(),
                    preferences.getStringSet(Ps2Extras.enabledKey(crc), emptySet()).orEmpty(),
                )
            }
            return CheatLibrary.migrate(
                currentFormat,
                preferences.getString(key, "").orEmpty(),
                preferences.getBoolean(enabledKey, false),
            )
        }
        // Never re-enable old codes if a newer saved library cannot be decoded.
        return runCatching {
            require(stored.length <= MAX_STORED_CHARS)
            val json = JSONObject(stored)
            val items = json.getJSONArray("entries")
            require(items.length() <= CheatLibrary.MAX_ENTRIES)
            val entries =
                (0 until items.length()).map { index ->
                    val entry = items.getJSONObject(index)
                    CheatEntry(
                        entry.getString("name"),
                        entry.getString("code"),
                        entry.getBoolean("enabled"),
                        entry.optBoolean("favorite", false),
                        entry.optString("source", CheatEntry.SOURCE_MANUAL),
                    )
                }
            CheatLibrary(json.getBoolean("enabled"), entries).takeIf { it.isValid(currentFormat) }
                ?: CheatLibrary()
        }.getOrDefault(CheatLibrary())
    }

    fun active(): List<String> = format?.let { load().active(it) }.orEmpty()

    fun save(library: CheatLibrary): Boolean {
        val currentFormat = requireNotNull(format)
        require(library.isValid(currentFormat))
        val entries = JSONArray()
        library.entries.forEach { entry ->
            val normalized =
                checkNotNull(
                    currentFormat.parseEntry(entry.code),
                ).joinToString("\n")
            entries.put(
                JSONObject()
                    .put("name", entry.name.trim())
                    .put("code", normalized)
                    .put("enabled", entry.enabled)
                    .put("favorite", entry.favorite)
                    .put("source", entry.source),
            )
        }
        val json = JSONObject().put("enabled", library.enabled).put("entries", entries).toString()
        if (json.length > MAX_STORED_CHARS) return false
        preferences.edit {
            putString(libraryKey, json)
            remove(key)
            remove(enabledKey)
        }
        return true
    }

    private companion object {
        const val MAX_STORED_CHARS = 1048576
    }
}
