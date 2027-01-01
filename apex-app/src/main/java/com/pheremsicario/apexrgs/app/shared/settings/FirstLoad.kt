package com.pheremsicario.apexrgs.app.shared.settings

import com.pheremsicario.apexrgs.lib.controller.ControllerTypePrefs

/**
 * First-launch optimizing screen bookkeeping. The screen only shows
 * when real work happens: a game with no saved settings gets the Auto
 * preset for the detected hardware applied and written; a material
 * preset or hardware change since the last recorded launch re-shows
 * it with the reason. Games that already had settings before this
 * existed are recorded silently — never overwritten, never shown a
 * fake optimizing pass.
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
    /** Apply the Auto preset for the detected hardware as part of this launch. */
    val autoApply: Boolean = false,
    /** Persist the record even when the screen does not show. */
    val recordSilently: Boolean = false,
)

object FirstLoadLogic {
    fun preferenceKey(gameKey: String): String = "first_load_done_${ControllerTypePrefs.hashKey(gameKey)}"

    fun decide(
        record: FirstLoadRecord?,
        hasExistingSettings: Boolean,
        presetLabel: String,
        tier: String,
        fingerprint: String,
    ): FirstLoadDecision =
        when {
            record == null && !hasExistingSettings ->
                FirstLoadDecision(
                    show = true,
                    reason = FirstLoadReason.FIRST_LAUNCH,
                    autoApply = true,
                )
            record == null ->
                FirstLoadDecision(show = false, recordSilently = true)
            record.fingerprint != fingerprint || record.tier != tier ->
                FirstLoadDecision(
                    show = true,
                    reason = FirstLoadReason.HARDWARE_CHANGED,
                    // Only re-apply Auto while the preset in effect is
                    // still the one Auto applied; a player's own
                    // preset or Custom setup is never overwritten.
                    autoApply =
                        record.autoAppliedProfile != null &&
                            presetLabel == record.autoAppliedProfile,
                )
            record.presetLabel != presetLabel ->
                FirstLoadDecision(show = true, reason = FirstLoadReason.PRESET_CHANGED)
            else -> FirstLoadDecision(show = false)
        }

    /** Plain list of what is actually applied for a PS2 launch. */
    fun ps2Changes(
        presetLabel: String,
        graphics: Ps2Graphics,
    ): List<String> =
        listOf(
            "Preset: ${presetDisplayName(presetLabel)}",
            "Renderer: OpenGL",
            "Internal resolution: ${graphics.scale ?: "1x"}",
            "Frame cap: ${graphics.frameCap ?: "native"}",
            "EE cycle rate: ${graphics.eeCycleRate ?: "100% (default)"}",
            "EE cycle skip: ${graphics.eeCycleSkip ?: "disabled"}",
            "Blending accuracy: ${graphics.blendingAccuracy ?: "Basic"}",
            "Anisotropic filtering: ${graphics.anisotropicFiltering ?: "disabled"}",
            "Hardware download: ${graphics.hwDownloadMode ?: "Accurate"}",
            "Texture filtering: ${graphics.textureFiltering ?: "Bilinear (PS2)"}",
            "Trilinear filtering: ${graphics.trilinearFiltering ?: "Automatic"}",
            "FXAA: ${if (graphics.fxaa) "on" else "off"}",
            "Dithering: ${graphics.dithering ?: "Unscaled"}",
            "Adaptive output: ${if (graphics.adaptiveOutput) "on" else "off"}",
            "MTVU: ${if (graphics.mtvu) "on" else "off"} · " +
                "Instant VU1: ${if (graphics.instantVu1) "on" else "off"}",
            "Audio buffer: ${graphics.audioBuffer ?: "standard"}",
        )

    /** Plain list for other systems: profile, surface cap, seeded defaults. */
    fun profileChanges(
        presetLabel: String,
        maxSurfaceHeight: Int?,
        seededDefaults: List<Pair<String, String>>,
    ): List<String> =
        buildList {
            add("Preset: ${presetDisplayName(presetLabel)}")
            add(
                "Display cap: " +
                    (maxSurfaceHeight?.let { "${it}p" } ?: "full display resolution"),
            )
            seededDefaults.forEach { (key, value) -> add("$key: $value") }
            add("Saved core options still win over these defaults")
        }

    fun presetDisplayName(label: String): String =
        when (label) {
            Ps2Graphics.BATTERY -> "Battery saver"
            "speed" -> "Speed"
            "balanced" -> "Balanced"
            "quality" -> "Quality"
            Ps2Graphics.CUSTOM -> "Custom"
            else -> "Auto"
        }
}
