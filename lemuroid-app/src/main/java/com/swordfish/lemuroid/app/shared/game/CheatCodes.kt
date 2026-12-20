package com.swordfish.lemuroid.app.shared.game

import android.content.SharedPreferences
import androidx.core.content.edit
import com.swordfish.lemuroid.lib.library.db.entity.Game
import java.util.Locale

enum class CheatFormat(val hint: String, private val pattern: Regex) {
    NES("Game Genie", Regex("[APZLGITYEOXUKSVN]{6}([APZLGITYEOXUKSVN]{2})?")),
    SNES("Game Genie / Pro Action Replay", Regex("[0-9A-F]{4}-?[0-9A-F]{4}")),
    GB("Game Genie / GameShark", Regex("[0-9A-F]{3}-[0-9A-F]{3}(-[0-9A-F]{3})?|[0-9A-F]{8}")),
    GBA("GameShark / CodeBreaker", Regex("[0-9A-F]{8} [0-9A-F]{4}([0-9A-F]{4})?")),
    ;

    fun parse(text: String): List<String>? {
        if (text.length > MAX_LENGTH) return null
        val codes = text.lines().map { it.trim().uppercase(Locale.ROOT) }.filter { it.isNotBlank() }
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
                else -> null
            }
    }
}

class CheatCodes(private val preferences: SharedPreferences, game: Game) {
    private val key = "cheats_${game.systemId}_${game.fileUri}"
    private val enabledKey = "enabled_$key"
    private val format = CheatFormat.forSystem(game.systemId)

    val text get() = preferences.getString(key, "").orEmpty()
    val enabled get() = preferences.getBoolean(enabledKey, false)

    fun active(): List<String> = if (enabled) format?.parse(text).orEmpty() else emptyList()

    fun save(
        codes: List<String>,
        enabled: Boolean,
    ) {
        preferences.edit {
            if (codes.isEmpty()) {
                remove(key)
                remove(enabledKey)
            } else {
                putString(key, codes.joinToString("\n"))
                putBoolean(enabledKey, enabled)
            }
        }
    }
}
