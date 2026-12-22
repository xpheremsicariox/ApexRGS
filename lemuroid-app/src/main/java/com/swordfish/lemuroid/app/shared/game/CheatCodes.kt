package com.swordfish.lemuroid.app.shared.game

import android.content.SharedPreferences
import androidx.core.content.edit
import com.swordfish.lemuroid.lib.library.db.entity.Game
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale

enum class CheatFormat(val hint: String, private val pattern: Regex) {
    NES("Game Genie", Regex("[APZLGITYEOXUKSVN]{6}([APZLGITYEOXUKSVN]{2})?")),
    SNES("Game Genie / Pro Action Replay", Regex("[0-9A-F]{4}-?[0-9A-F]{4}")),
    GB("Game Genie / GameShark", Regex("[0-9A-F]{3}-[0-9A-F]{3}(-[0-9A-F]{3})?|[0-9A-F]{8}")),
    GBA("GameShark / CodeBreaker", Regex("[0-9A-F]{8} [0-9A-F]{4}([0-9A-F]{4})?")),
    PSX("GameShark / Action Replay — 80012345 0001", Regex("[0-9A-F]{8} [0-9A-F]{4}")),
    GENESIS(
        "Game Genie / Action Replay — AAAA-AAAA / FFFFFF:0001",
        Regex("[ABCDEFGHJKLMNPRSTVWXYZ0123456789]{4}-[ABCDEFGHJKLMNPRSTVWXYZ0123456789]{4}|[0-9A-F]{6}:[0-9A-F]{4}"),
    ),
    ;

    fun parse(text: String): List<String>? {
        if (text.length > MAX_LENGTH) return null
        val codes =
            text.lines()
                .map { it.trim().uppercase(Locale.ROOT).replace(Regex("[ \\t]+"), " ") }
                .filter { it.isNotBlank() }
        return codes.takeIf { it.size <= MAX_CODES && it.all(pattern::matches) }
    }

    companion object {
        const val MAX_LENGTH = 1024
        const val MAX_CODES = 32

        fun forSystem(system: String) =
            when (system) {
                "nes" -> NES
                "snes" -> SNES
                "gb", "gbc" -> GB
                "gba" -> GBA
                "psx" -> PSX
                "md" -> GENESIS
                else -> null
            }
    }
}

data class CheatEntry(
    val name: String,
    val code: String,
    val enabled: Boolean = false,
)

data class CheatLibrary(
    val enabled: Boolean = false,
    val entries: List<CheatEntry> = emptyList(),
) {
    fun isValid(format: CheatFormat): Boolean {
        if (entries.size > CheatFormat.MAX_CODES) return false
        if (entries.sumOf { it.code.length } > CheatFormat.MAX_LENGTH) return false
        if (entries.any { it.name.isBlank() || it.name.length > MAX_NAME }) return false
        val parsed = entries.map { format.parse(it.code) ?: return false }
        return parsed.none { it.isEmpty() } && parsed.sumOf { it.size } <= CheatFormat.MAX_CODES
    }

    fun active(format: CheatFormat): List<String> {
        if (!enabled || !isValid(format)) return emptyList()
        return entries.filter { it.enabled }.flatMap { entry ->
            val lines = checkNotNull(format.parse(entry.code))
            // PCSX ReARMed expects conditional and following write lines in one cheat.
            // Other existing cores retain their previously supported per-line submission.
            if (format == CheatFormat.PSX) listOf(lines.joinToString("+")) else lines
        }
    }

    companion object {
        const val MAX_NAME = 80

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

class CheatCodes(private val preferences: SharedPreferences, game: Game) {
    private val key = "cheats_${game.systemId}_${game.fileUri}"
    private val enabledKey = "enabled_$key"
    private val libraryKey = "library_v2_$key"
    private val format = CheatFormat.forSystem(game.systemId)

    fun load(): CheatLibrary {
        val currentFormat = format ?: return CheatLibrary()
        val stored = preferences.getString(libraryKey, null)
        if (stored == null) {
            return CheatLibrary.migrate(
                currentFormat,
                preferences.getString(key, "").orEmpty(),
                preferences.getBoolean(enabledKey, false),
            )
        }
        // Never re-enable old codes if a newer saved library cannot be decoded.
        return runCatching {
            require(stored.length <= 16384)
            val json = JSONObject(stored)
            val items = json.getJSONArray("entries")
            require(items.length() <= CheatFormat.MAX_CODES)
            val entries =
                (0 until items.length()).map { index ->
                    val entry = items.getJSONObject(index)
                    CheatEntry(entry.getString("name"), entry.getString("code"), entry.getBoolean("enabled"))
                }
            CheatLibrary(json.getBoolean("enabled"), entries).takeIf { it.isValid(currentFormat) }
                ?: CheatLibrary()
        }.getOrDefault(CheatLibrary())
    }

    fun active(): List<String> = format?.let { load().active(it) }.orEmpty()

    fun save(library: CheatLibrary) {
        val currentFormat = requireNotNull(format)
        require(library.isValid(currentFormat))
        val entries = JSONArray()
        library.entries.forEach { entry ->
            val normalized = checkNotNull(currentFormat.parse(entry.code)).joinToString("\n")
            entries.put(
                JSONObject()
                    .put("name", entry.name.trim())
                    .put("code", normalized)
                    .put("enabled", entry.enabled),
            )
        }
        val json = JSONObject().put("enabled", library.enabled).put("entries", entries)
        preferences.edit {
            putString(libraryKey, json.toString())
            remove(key)
            remove(enabledKey)
        }
    }
}
