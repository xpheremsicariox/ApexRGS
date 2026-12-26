package com.pheremsicario.apexrgs.app.shared.game

import android.content.SharedPreferences
import com.pheremsicario.apexrgs.lib.library.db.entity.Game

/** Only exact BOOT2 serial and ELF CRC pairs. Never interpret a downloaded code as a PS2 address. */
object PlayCheats {
    data class Preset(val id: String, val title: String)

    fun presets(release: String?): List<Preset> =
        when (release) {
            "SLES-53702_6BA2F6B9" ->
                listOf(Preset("health", "Refill Leon’s health"), Preset("pesetas", "Max pesetas"))
            "SLUS-21059_652050D2" ->
                listOf(Preset("p1", "Refill player 1 health"), Preset("p2", "Refill player 2 health"))
            "SCES-50492_941BB7D9" -> listOf(Preset("gil", "Max gil"))
            "SCUS-97481_2F123FD8" -> listOf(Preset("orbs", "Max red orbs"))
            else -> emptyList()
        }

    fun commands(
        release: String?,
        selected: Set<String>,
    ): List<String> = presets(release).filter { it.id in selected }.map { "$release/${it.id}" }

    fun key(
        game: Game,
        release: String,
    ) = "play_presets_${release}_${game.fileUri}"

    fun lastDiscKey(game: Game) = "play_disc_${game.fileUri}"

    fun selected(
        prefs: SharedPreferences,
        game: Game,
        release: String,
    ): Set<String> =
        prefs.getStringSet(key(game, release), emptySet()).orEmpty().intersect(presets(release).map { it.id }.toSet())
}
