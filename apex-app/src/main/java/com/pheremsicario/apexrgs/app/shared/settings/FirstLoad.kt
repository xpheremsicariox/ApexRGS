package com.pheremsicario.apexrgs.app.shared.settings

import com.pheremsicario.apexrgs.lib.controller.ControllerTypePrefs

/**
 * First-launch optimizing screen bookkeeping. The versioned flag
 * means every game — including ones with settings saved before this
 * screen existed — gets the screen once after the update: hardware
 * scan, preset choice (Auto/Balanced/Speed/Quality, scan pick
 * preselected), Start applies the choice and writes the rows before
 * the game loads. Later launches go straight to Preparing unless the
 * preset or hardware materially changed, which re-shows the screen
 * with the reason. Nothing is recorded silently and no preset is
 * applied without the Start tap.
 */
data class FirstLoadRecord(
    val presetLabel: String,
    val tier: String,
    val fingerprint: String,
    /** Preset Auto applied on first launch, while it is still in effect. */
    val autoAppliedProfile: String? = null,
) {
    fun encode(): String =
        listOf(presetLabel, tier, fingerprint, autoAppliedProfile.orEmpty())
            .joinToString("|") { it.replace("|", "/") }

    companion object {
        fun decode(encoded: String?): FirstLoadRecord? {
            val parts = encoded?.split("|") ?: return null
            if (parts.size < 3 || parts[0].isEmpty()) return null
            return FirstLoadRecord(
                presetLabel = parts[0],
                tier = parts[1],
                fingerprint = parts[2],
                autoAppliedProfile = parts.getOrNull(3)?.takeIf { it.isNotEmpty() },
            )
        }
    }
}

enum class FirstLoadReason {
    FIRST_LAUNCH,
    PRESET_CHANGED,
    HARDWARE_CHANGED,
}

data class FirstLoadDecision(
    val show: Boolean,
    val reason: FirstLoadReason? = null,
)

object FirstLoadLogic {
    // Versioned: v1 silently recorded pre-existing games, so those
    // games never saw the screen. v2 shows it once for every game.
    fun preferenceKey(gameKey: String): String = "first_load_v2_done_${ControllerTypePrefs.hashKey(gameKey)}"

    /** Preset choices on the optimizing screen, Auto first. */
    val choiceKeys = listOf(Ps2Graphics.INHERIT, "speed", "balanced", "quality", Ps2Graphics.BATTERY)

    /** Keep-current chip key, offered when the saved setup is Battery/Custom. */
    const val KEEP_CURRENT = "keep_current"

    /**
     * Choices for one game: the five presets, plus Keep current
     * when the saved setup is Custom (hand-tuned rows must never
     * be overwritten by a preselected Auto). Returns choices to
     * the preselected key: Auto normally, Keep current for Custom.
     */
    fun choicesFor(currentLabel: String): Pair<List<String>, String> =
        if (currentLabel == Ps2Graphics.CUSTOM) {
            (listOf(KEEP_CURRENT) + choiceKeys) to KEEP_CURRENT
        } else {
            choiceKeys to Ps2Graphics.INHERIT
        }

    fun decide(
        record: FirstLoadRecord?,
        presetLabel: String,
        tier: String,
        fingerprint: String,
    ): FirstLoadDecision =
        when {
            // No v2 record: first launch after the update, whether
            // or not the game already has saved settings.
            record == null ->
                FirstLoadDecision(show = true, reason = FirstLoadReason.FIRST_LAUNCH)
            record.fingerprint != fingerprint || record.tier != tier ->
                FirstLoadDecision(show = true, reason = FirstLoadReason.HARDWARE_CHANGED)
            record.presetLabel != presetLabel ->
                FirstLoadDecision(show = true, reason = FirstLoadReason.PRESET_CHANGED)
            else -> FirstLoadDecision(show = false)
        }

    /**
     * Short plain summary of what is actually applied for a PS2
     * launch: three lines, not a settings dump. The full rows live
     * in the per-game Settings screen.
     */
    fun ps2Changes(
        presetLabel: String,
        graphics: Ps2Graphics,
    ): List<String> =
        listOf(
            "Preset: ${presetDisplayName(presetLabel)}",
            if ((graphics.scale ?: "1x") == "1x") {
                "Picture: standard"
            } else {
                "Picture: sharper"
            },
            if ((graphics.frameCap ?: "native") == "30") {
                "Smoother, steadier frame rate"
            } else {
                "Full frame rate"
            },
        )

    /** Short plain summary for other systems. */
    fun profileChanges(
        presetLabel: String,
        maxSurfaceHeight: Int?,
        seededDefaults: List<Pair<String, String>>,
    ): List<String> =
        listOf(
            "Preset: ${presetDisplayName(presetLabel)}",
            if (maxSurfaceHeight != null) "Softer picture for smoother play" else "Full picture quality",
        )

    fun presetDisplayName(label: String): String =
        when (label) {
            Ps2Graphics.BATTERY -> "Battery saver"
            "speed" -> "Speed"
            "balanced" -> "Balanced"
            "quality" -> "Quality"
            Ps2Graphics.CUSTOM -> "Custom"
            KEEP_CURRENT -> "Keep current"
            else -> "Auto"
        }
}
