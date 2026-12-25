package com.swordfish.lemuroid.lib.core

/**
 * Curated PCSX ReARMed (PSX) core-option knowledge.
 *
 * The bundled core revision is unknown (provenance unverified), and
 * upstream renamed keys over time -- frameskip is
 * `pcsx_rearmed_frameskip` in older builds and
 * `pcsx_rearmed_frameskip_type` in newer ones, interlace gained a
 * `_v2` key, memcard/multitap split into per-slot keys. So every
 * consumer must render/push only variables the running core
 * actually returned; this object only supplies titles, help,
 * restart classification and value validation for known keys.
 */
object PcsxRearmedOptions {
    const val DRC = "pcsx_rearmed_drc"
    const val BIOS = "pcsx_rearmed_bios"
    const val REGION = "pcsx_rearmed_region"
    const val BOOTLOGO = "pcsx_rearmed_show_bios_bootlogo"
    const val PSXCLOCK = "pcsx_rearmed_psxclock"
    const val FRAMESKIP = "pcsx_rearmed_frameskip"
    const val FRAMESKIP_TYPE = "pcsx_rearmed_frameskip_type"
    const val ENHANCEMENT = "pcsx_rearmed_neon_enhancement_enable"
    const val ENHANCEMENT_NO_MAIN = "pcsx_rearmed_neon_enhancement_no_main"
    const val INTERLACE = "pcsx_rearmed_neon_interlace_enable"
    const val INTERLACE_V2 = "pcsx_rearmed_neon_interlace_enable_v2"
    const val DITHERING = "pcsx_rearmed_dithering"
    const val MEMCARD1 = "pcsx_rearmed_memcard1"
    const val MEMCARD2 = "pcsx_rearmed_memcard2"
    const val ASYNC_CD = "pcsx_rearmed_async_cd"
    const val PAD1TYPE = "pcsx_rearmed_pad1type"
    const val PAD2TYPE = "pcsx_rearmed_pad2type"

    /**
     * Pad-type keys synced from the Controller tab pad chips.
     * PCSX ReARMed decides the emulated pad from these options and
     * they win over the frontend setControllerType device: with
     * the core holding "standard" the DualShock overlay shows
     * sticks the console never sees, and with "default" the
     * DualShock device subclass falls through to no pad at all
     * (whole pad dead, Mike 2026-12-25). Apex never set them
     * before, so the core default silently overrode the per-game
     * pad choice. Only ports 1-2 are synced; pad3-8 keys stay
     * untouched (multitap is honesty-disabled).
     */
    val padTypeKeys = setOf(PAD1TYPE, PAD2TYPE)

    fun isPadTypeKey(key: String): Boolean = key in padTypeKeys

    /** Frontend pad config name -> core pad-type value. */
    fun padTypeFor(controllerName: String?): String? =
        when (controllerName?.lowercase()) {
            "standard" -> "standard"
            "dualshock" -> "dualshock"
            "analog" -> "analog"
            else -> null
        }

    /**
     * Pad variables for a selected frontend pad, port 2 mirroring
     * port 1 so an early game on Standard is consistent on both
     * ports. Empty for pads with no PCSX mapping.
     */
    fun padVariables(controllerName: String?): List<CoreVariable> {
        val padType = padTypeFor(controllerName) ?: return emptyList()
        return listOf(CoreVariable(PAD1TYPE, padType), CoreVariable(PAD2TYPE, padType))
    }

    /**
     * Force pad1/pad2 type from the per-game selected pad,
     * overriding any saved system-scoped `cv_psx_*pad1type`.
     * The result is only handed to the core; it is never
     * persisted back as a cv_ preference, which would leak one
     * game's pad choice into every PS1 game.
     */
    fun withPadType(
        variables: Map<String, String>,
        controllerName: String?,
    ): Map<String, String> {
        val padType = padTypeFor(controllerName) ?: return variables
        return variables + mapOf(PAD1TYPE to padType, PAD2TYPE to padType)
    }

    /**
     * A live Standard <-> DualShock switch is restart-required in
     * practice: the core/game latch the pad at boot, and pushing
     * pad1type + setControllerType mid-game left the whole
     * DualShock dead in Mortal Kombat 4 while diagnostics showed
     * dualshock/517 (Mike's video, 2026-12-25). Switching back to
     * the boot pad worked immediately. So the UI must treat a
     * selected pad that differs from the pad active at boot (or
     * last restart) as pending -- "applies next start" with a
     * Restart button -- never as silently live. Unknown active
     * pad (not yet initialized) is not pending.
     */
    fun padSwitchPending(
        activePadName: String?,
        selectedPadName: String?,
    ): Boolean =
        activePadName != null &&
            selectedPadName != null &&
            !activePadName.equals(selectedPadName, ignoreCase = true)

    /** What a pad-chip tap may do to the running core. */
    enum class PadSwitchDecision {
        /** PCSX, different pad: save selection only. No core
         * variables, no setControllerType, no overlay switch --
         * pushing any of those live unplugged the pad in MK4
         * ("PLEASE INSERT CONTROLLER", Mike's video 2026-12-25).
         * The active pad keeps working until restart/relaunch. */
        PENDING_ONLY,

        /** Selected pad is the active pad: pending clears, the
         * running core already has this pad, nothing to push. */
        CLEAR_PENDING,

        /** Non-PCSX core (or pad not yet initialized): the
         * existing live-apply path is unchanged. */
        APPLY_LIVE,
    }

    fun padSwitchDecision(
        isPcsx: Boolean,
        activePadName: String?,
        selectedPadName: String?,
    ): PadSwitchDecision =
        when {
            !isPcsx || activePadName == null || selectedPadName == null ->
                PadSwitchDecision.APPLY_LIVE
            activePadName.equals(selectedPadName, ignoreCase = true) ->
                PadSwitchDecision.CLEAR_PENDING
            else -> PadSwitchDecision.PENDING_ONLY
        }

    /**
     * Active vs pending pad state. [select] only records the
     * per-game choice; [applyOnRestart] is the sole transition
     * that makes a pending pad active, and it runs as part of
     * the restart/relaunch boot, never mid-game.
     */
    data class PadSelection(
        val activePadName: String?,
        val selectedPadName: String?,
    ) {
        val pending: Boolean get() = padSwitchPending(activePadName, selectedPadName)

        fun select(name: String): PadSelection = copy(selectedPadName = name)

        fun applyOnRestart(): PadSelection = copy(activePadName = selectedPadName)

        /** Diagnostics label naming both pads honestly. */
        fun diagnosticsLabel(): String =
            if (pending) {
                "Active: ${activePadName ?: "?"} · Pending: ${selectedPadName ?: "?"}"
            } else {
                "Active: ${activePadName ?: selectedPadName ?: "?"}"
            }
    }

    val frameskipKeys = setOf(FRAMESKIP, FRAMESKIP_TYPE)

    fun isFrameskipKey(key: String): Boolean = key in frameskipKeys || key.startsWith("pcsx_rearmed_frameskip_")

    fun isMultitapKey(key: String): Boolean = key == "pcsx_rearmed_multitap" || key.startsWith("pcsx_rearmed_multitap")

    /**
     * Options that must never be pushed into a running core. They
     * persist and apply on next game start; the menu row labels
     * them "Applies next start" before the tap.
     */
    private val restartRequiredKeys =
        setOf(
            BIOS,
            REGION,
            DRC,
            BOOTLOGO,
            MEMCARD1,
            MEMCARD2,
            ASYNC_CD,
            ENHANCEMENT,
            ENHANCEMENT_NO_MAIN,
            INTERLACE,
            INTERLACE_V2,
        )

    fun isRestartRequired(key: String): Boolean =
        key in restartRequiredKeys ||
            isMultitapKey(key) ||
            // RGB32 / 32-bit color class options are reload-only upstream.
            "rgb32" in key ||
            "32bit" in key ||
            "32_bit" in key

    private val curatedTitles =
        mapOf(
            DRC to "Dynamic recompiler (fast CPU)",
            BIOS to "BIOS (Auto = your imported BIOS, HLE = emulated)",
            REGION to "Region",
            BOOTLOGO to "Show BIOS boot logo (breaks some games)",
            PSXCLOCK to "PSX CPU clock",
            FRAMESKIP to "Frameskip",
            FRAMESKIP_TYPE to "Frameskip",
            ENHANCEMENT to "Enhanced resolution (slow)",
            ENHANCEMENT_NO_MAIN to "Enhanced resolution speed hack (glitches)",
            INTERLACE to "Interlacing mode",
            INTERLACE_V2 to "Interlacing mode",
            DITHERING to "Dithering",
            MEMCARD1 to "Memory card 1 type",
            MEMCARD2 to "Second memory card",
            ASYNC_CD to "CD access method",
            PAD1TYPE to "Pad 1 type (synced from Controller tab)",
            PAD2TYPE to "Pad 2 type (synced from Controller tab)",
            "pcsx_rearmed_multitap" to "Multitap",
            "pcsx_rearmed_multitap1" to "Multitap (port 1)",
            "pcsx_rearmed_multitap2" to "Multitap (port 2)",
            "pcsx_rearmed_vibration" to "Vibration (DualShock rumble)",
            "pcsx_rearmed_analog_axis_modifier" to "Analog axis bounds",
        )

    fun curatedTitle(key: String): String? =
        curatedTitles[key] ?: when {
            key.startsWith("pcsx_rearmed_frameskip_") -> "Frameskip ${key.substringAfterLast('_')}"
            isMultitapKey(key) -> "Multitap"
            "analog" in key && "combo" in key -> "Analog mode toggle combo"
            else -> null
        }

    fun helpText(key: String): String? =
        when {
            key == DRC ->
                "On is much faster. Turn off only for a game that glitches or hangs with it on. " +
                    "Applies next start."
            key == BIOS ->
                "Auto uses a BIOS you imported in Settings > BIOS and falls back to HLE. " +
                    "HLE can black-screen or break memory cards in some games. Applies next start."
            key == REGION -> "Auto follows the disc. Force NTSC/PAL only for a misdetected game. Applies next start."
            key == BOOTLOGO -> "Off is safer; the boot logo breaks some games. Applies next start."
            key == PSXCLOCK ->
                "Leave on Auto (57) unless a game runs too slow or hangs; higher can glitch."
            isFrameskipKey(key) ->
                "Skips frames for speed at the cost of smoothness. Off/Auto is smoothest."
            key == ENHANCEMENT ->
                "Double resolution, heavy on this phone. Quality profile only. Applies next start."
            key == ENHANCEMENT_NO_MAIN -> "Speed hack for enhanced resolution; causes glitches. Applies next start."
            key == INTERLACE || key == INTERLACE_V2 -> "Fake scanlines / interlace handling. Applies next start."
            key == DITHERING -> "On matches real PS1 color banding cover-up; off is cleaner but bands more."
            key == MEMCARD1 ->
                "Changing card type applies next start and can hide existing saves. Leave as-is unless you know why."
            key == MEMCARD2 ->
                "Slot 2 card (pcsx-card2.mcd) is shared by all games. Applies next start."
            key == ASYNC_CD ->
                "Async can reduce stutter on slow storage; precache is CHD only and uses RAM. Applies next start."
            isPadTypeKey(key) ->
                "Synced from the Controller tab pad type for this game; changing it here " +
                    "would fight that choice, so this row is hidden there. Switching " +
                    "is pending until restart; the active pad keeps working."
            isMultitapKey(key) ->
                "Not routed by ApexRGS yet: enabling it can break normal pad input. Leave disabled."
            "analog" in key && "combo" in key ->
                "In-game analog/digital toggle combo. Early games may need Standard pad or analog off."
            key == "pcsx_rearmed_vibration" -> "Needs DualShock pad type and a game with rumble support."
            else -> null
        }

    /**
     * Validate values for known keys. Unknown PCSX keys (negcon,
     * guncon, SPU, per-game fixes...) pass through untouched so a
     * menu change to an extra option survives relaunch; known keys
     * with impossible values fall back to [defaults] or drop.
     */
    fun sanitize(
        variables: Map<String, String>,
        defaults: Map<String, String> = emptyMap(),
    ): Map<String, String> {
        val clean = linkedMapOf<String, String>()
        for ((key, value) in variables) {
            val valid = isValidValue(key, value)
            when {
                valid -> clean[key] = value
                defaults[key]?.takeIf { isValidValue(key, it) } != null ->
                    clean[key] = defaults.getValue(key)
                // Invalid known value with no valid default: drop it
                // rather than handing the native core nonsense.
            }
        }
        return clean
    }

    fun isValidValue(
        key: String,
        value: String,
    ): Boolean =
        when (key) {
            DRC, BOOTLOGO, ENHANCEMENT, ENHANCEMENT_NO_MAIN, DITHERING,
            "pcsx_rearmed_vibration", "pcsx_rearmed_duping_enable",
            -> value in setOf("enabled", "disabled")
            // Newer builds may expose interlace/memcard2 as type lists;
            // only reject values that are clearly not option tokens.
            INTERLACE, INTERLACE_V2, MEMCARD1, MEMCARD2 ->
                value.isNotBlank() && value.length <= 32
            // "default" is deliberately invalid: upstream it makes
            // the frontend DualShock device fall through to no pad.
            PAD1TYPE, PAD2TYPE ->
                value in setOf("standard", "analog", "dualshock", "negcon", "none")
            BIOS -> value in setOf("auto", "HLE", "hle")
            REGION -> value in setOf("auto", "NTSC", "PAL", "ntsc", "pal")
            ASYNC_CD -> value in setOf("sync", "async", "precache")
            FRAMESKIP -> value in setOf("0", "1", "2", "3")
            PSXCLOCK ->
                value == "auto" ||
                    (value.toIntOrNull()?.let { it in 30..100 } == true)
            else -> true
        }

    /**
     * BIOS row state. [detectedDescriptions] are catalog descriptions
     * of BIOS files found in the system folder (empty = none).
     * Region warning only when both the disc title region and a
     * detected BIOS region are actually known -- never guessed.
     */
    fun biosStatusText(
        detectedDescriptions: List<String>,
        gameTitle: String,
    ): String {
        if (detectedDescriptions.isEmpty()) {
            return "HLE mode (no BIOS imported). Most games boot; some black-screen or " +
                "break memory cards. Import your own BIOS in Settings > BIOS, then set " +
                "BIOS to Auto and restart the game. ApexRGS never bundles or downloads BIOS."
        }
        val detected = detectedDescriptions.joinToString(", ")
        val gameRegion = regionOf(gameTitle)
        val biosRegions = detectedDescriptions.mapNotNull { regionOf(it) }.toSet()
        val mismatch =
            if (gameRegion != null && biosRegions.isNotEmpty() && gameRegion !in biosRegions) {
                " Warning: game looks $gameRegion but detected BIOS is " +
                    "${biosRegions.joinToString("/")}; import a matching-region BIOS " +
                    "in Settings > BIOS if it fails to boot."
            } else {
                ""
            }
        return "Detected: $detected. BIOS Auto uses it on next start; " +
            "import/change in Settings > BIOS.$mismatch"
    }

    fun regionOf(text: String): String? {
        val t = text.lowercase()
        return when {
            "ntsc-j" in t || "japan" in t || "(j)" in t -> "NTSC-J"
            "ntsc-u" in t || "usa" in t || "(u)" in t || "north america" in t -> "NTSC-U"
            "pal" in t || "europe" in t || "(e)" in t -> "PAL"
            else -> null
        }
    }

    enum class Profile { SPEED, BALANCED, QUALITY }

    /**
     * Performance-profile defaults, filtered to variables the core
     * advertised when [advertised] is known. At load time the
     * advertised set is not queryable yet, so callers pass null and
     * [sanitize] still validates every value; menu/profile UI can
     * pass the returned variables to prove which keys exist.
     * CPU clock is never overclocked by a profile: Auto, or the
     * stock 57 on cores that only advertise numeric values.
     */
    fun profileDefaults(
        profile: Profile,
        advertised: Map<String, List<String>>? = null,
    ): List<CoreVariable> {
        val wanted =
            when (profile) {
                Profile.SPEED ->
                    listOf(
                        DRC to "enabled",
                        ENHANCEMENT to "disabled",
                        ENHANCEMENT_NO_MAIN to "disabled",
                        DITHERING to "disabled",
                        PSXCLOCK to "auto",
                        FRAMESKIP_TYPE to "auto",
                    )
                Profile.BALANCED ->
                    listOf(
                        DRC to "enabled",
                        ENHANCEMENT to "disabled",
                        ENHANCEMENT_NO_MAIN to "disabled",
                        DITHERING to "enabled",
                        PSXCLOCK to "auto",
                    )
                Profile.QUALITY ->
                    listOf(
                        DRC to "enabled",
                        ENHANCEMENT to "enabled",
                        DITHERING to "enabled",
                        PSXCLOCK to "auto",
                    )
            }
        return wanted.mapNotNull { (key, value) ->
            val values = advertised?.get(key)
            when {
                advertised == null -> CoreVariable(key, value)
                values == null -> null
                value in values -> CoreVariable(key, value)
                key == PSXCLOCK && "57" in values -> CoreVariable(key, "57")
                else -> null
            }
        }
    }
}
