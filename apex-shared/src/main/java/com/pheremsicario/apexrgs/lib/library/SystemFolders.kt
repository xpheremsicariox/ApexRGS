package com.pheremsicario.apexrgs.lib.library

/**
 * Per-system folder layout inside the user's ROMs directory,
 * mirroring the PS1/PSP/PS2 setup for every system:
 *
 * - ROMs go in a folder named for the system (`lynx/`, `segacd/`,
 *   `nes/`, ...). The nearest matching folder decides the system
 *   for shared formats, gated by the system's supported extensions.
 * - BIOS setup is in-app (Settings > BIOS and firmware, PS2-style);
 *   `bios/<system>/` in the ROM root is a bonus scanner import ONLY
 *   for systems that cannot boot
 *   without it: Lynx (`bios/lynx/lynxboot.img`), Sega CD
 *   (`bios/segacd/bios_CD_U.bin`) and PS2 (existing setup). Systems
 *   with HLE or merely optional BIOS (PS1, GBA, GB/GBC, SMS, GG,
 *   Genesis, NDS, Dreamcast) get no BIOS folder and no gate.
 *   Files under `bios/` never index as games.
 *
 * Folder names are case-insensitive and exact-segment matches only,
 * so "lynx backups" never selects Lynx. BIOS files are always
 * user-supplied; nothing here bundles or downloads firmware.
 */
object SystemFolders {
    /**
     * ROM folders the app creates itself in the ROM root on
     * scan/setup: one per system, because every system needs ROMs.
     * BIOS folders stay required-only (see [BIOS_REQUIRED_SYSTEMS]).
     */
    val AUTO_ROM_FOLDERS: List<String> =
        SystemID.entries.map { folderName(it) }.distinct()

    /** bios/<system>/ folders: only systems that cannot boot without BIOS. */
    val AUTO_BIOS_FOLDERS: List<String>
        get() = BIOS_REQUIRED_SYSTEMS.map { folderName(it) }

    /**
     * Create the per-system ROM folders (and required-only
     * bios/<system>/) in a writable ROM root so the user only
     * drops files in. Returns false when the root is not writable;
     * callers must not claim the folders exist then.
     */
    fun ensureRomFolders(root: java.io.File): Boolean {
        if (!root.isDirectory || !root.canWrite()) return false
        var ok = true
        for (name in AUTO_ROM_FOLDERS) {
            val dir = java.io.File(root, name)
            if (!dir.isDirectory && !dir.mkdirs()) ok = false
        }
        for (name in AUTO_BIOS_FOLDERS) {
            val bios = java.io.File(root, "bios/$name")
            if (!bios.isDirectory && !bios.mkdirs()) ok = false
        }
        return ok
    }

    /** Canonical folder name shown to users for each system. */
    fun folderName(system: SystemID): String =
        when (system) {
            SystemID.GENESIS -> "genesis"
            SystemID.PSX -> "ps1"
            SystemID.SEGACD -> "segacd"
            SystemID.GAMECUBE -> "gamecube"
            SystemID.PS2_DISC -> "ps2"
            SystemID.NGC -> "ngpc"
            SystemID.PC_ENGINE -> "pce"
            SystemID.ATARI2600 -> "atari2600"
            SystemID.ATARI7800 -> "atari7800"
            SystemID.NINTENDO_3DS -> "3ds"
            else -> system.dbname
        }

    /** Exact path to show when a required BIOS file is missing. */
    fun biosHint(
        system: SystemID,
        fileName: String,
    ): String = "bios/${folderName(system)}/$fileName"

    private val aliases: Map<String, SystemID> =
        mapOf(
            "nes" to SystemID.NES,
            "snes" to SystemID.SNES,
            "genesis" to SystemID.GENESIS,
            "mega drive" to SystemID.GENESIS,
            "megadrive" to SystemID.GENESIS,
            "md" to SystemID.GENESIS,
            "gb" to SystemID.GB,
            "game boy" to SystemID.GB,
            "gbc" to SystemID.GBC,
            "game boy color" to SystemID.GBC,
            "gba" to SystemID.GBA,
            "game boy advance" to SystemID.GBA,
            "n64" to SystemID.N64,
            "nintendo 64" to SystemID.N64,
            "sms" to SystemID.SMS,
            "master system" to SystemID.SMS,
            "sg-1000" to SystemID.SMS,
            "sg1000" to SystemID.SMS,
            "psp" to SystemID.PSP,
            "playstation portable" to SystemID.PSP,
            "nds" to SystemID.NDS,
            "ds" to SystemID.NDS,
            "nintendo ds" to SystemID.NDS,
            "gg" to SystemID.GG,
            "game gear" to SystemID.GG,
            "atari2600" to SystemID.ATARI2600,
            "atari 2600" to SystemID.ATARI2600,
            "2600" to SystemID.ATARI2600,
            "ps1" to SystemID.PSX,
            "psx" to SystemID.PSX,
            "playstation" to SystemID.PSX,
            "playstation 1" to SystemID.PSX,
            "fbneo" to SystemID.FBNEO,
            "arcade" to SystemID.FBNEO,
            "mame" to SystemID.MAME2003PLUS,
            "mame2003plus" to SystemID.MAME2003PLUS,
            "pce" to SystemID.PC_ENGINE,
            "pc engine" to SystemID.PC_ENGINE,
            "turbografx" to SystemID.PC_ENGINE,
            "turbografx-16" to SystemID.PC_ENGINE,
            "lynx" to SystemID.LYNX,
            "atari lynx" to SystemID.LYNX,
            "atari7800" to SystemID.ATARI7800,
            "atari 7800" to SystemID.ATARI7800,
            "7800" to SystemID.ATARI7800,
            "segacd" to SystemID.SEGACD,
            "sega cd" to SystemID.SEGACD,
            "mega cd" to SystemID.SEGACD,
            "mega-cd" to SystemID.SEGACD,
            "scd" to SystemID.SEGACD,
            "ngp" to SystemID.NGP,
            "neo geo pocket" to SystemID.NGP,
            // "ngc" stays GameCube (existing convention); the
            // Neo Geo Pocket Color folder is "ngpc".
            "ngpc" to SystemID.NGC,
            "neo geo pocket color" to SystemID.NGC,
            "ws" to SystemID.WS,
            "wonderswan" to SystemID.WS,
            "wsc" to SystemID.WSC,
            "wonderswan color" to SystemID.WSC,
            "dos" to SystemID.DOS,
            "3ds" to SystemID.NINTENDO_3DS,
            "nintendo 3ds" to SystemID.NINTENDO_3DS,
            "gamecube" to SystemID.GAMECUBE,
            "game cube" to SystemID.GAMECUBE,
            "gc" to SystemID.GAMECUBE,
            "ngc" to SystemID.GAMECUBE,
            "nintendo gamecube" to SystemID.GAMECUBE,
            "nintendo - gamecube" to SystemID.GAMECUBE,
            "nintendo gamecube (gc)" to SystemID.GAMECUBE,
            "gamecube (gc)" to SystemID.GAMECUBE,
            "nintendo game cube" to SystemID.GAMECUBE,
            // Exact folder names only: "dc" as a substring would
            // false-positive half the library, and sdc (Dreamcast)
            // must never collapse into scd (Sega CD).
            "dreamcast" to SystemID.DREAMCAST,
            "sega dreamcast" to SystemID.DREAMCAST,
            "sdc" to SystemID.DREAMCAST,
            "dc" to SystemID.DREAMCAST,
        )

    private fun segments(path: String?): List<String> =
        path
            ?.substringBeforeLast('/', "")
            ?.split('/')
            ?.map { it.substringAfterLast(':').trim().lowercase() }
            .orEmpty()

    /** True when the file sits under a `bios/` folder. */
    fun isBiosPath(path: String?): Boolean = "bios" in segments(path)

    /**
     * System named by a `bios/<system>/` folder, or null when the
     * file is not in a per-system BIOS folder.
     */
    fun biosSystemForPath(path: String?): SystemID? {
        val parts = segments(path)
        val biosIndex = parts.lastIndexOf("bios")
        if (biosIndex < 0 || biosIndex + 1 >= parts.size) return null
        val system =
            aliases[parts[biosIndex + 1]]
                ?: if (parts[biosIndex + 1] in PlayStationFolders.ps2Names) SystemID.PS2_DISC else null
        // Only systems that actually require BIOS to boot get a
        // per-system BIOS folder. Optional/HLE firmware keeps the
        // existing Settings import and is never gated here.
        return system?.takeIf { it in BIOS_REQUIRED_SYSTEMS }
    }

    /** Systems that cannot boot a game without user-supplied BIOS. */
    val BIOS_REQUIRED_SYSTEMS: Set<SystemID> =
        setOf(SystemID.LYNX, SystemID.SEGACD, SystemID.PS2_DISC)

    /** Nearest per-system ROM folder for a file, if any. */
    fun systemForPath(path: String?): SystemID? {
        if (isBiosPath(path)) return null
        for (part in segments(path).asReversed()) {
            aliases[part]?.let { return it }
        }
        return null
    }
}
