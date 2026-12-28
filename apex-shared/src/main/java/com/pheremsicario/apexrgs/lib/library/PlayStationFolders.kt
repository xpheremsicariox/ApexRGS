package com.pheremsicario.apexrgs.lib.library

// ISO headers and serials can look like PS1 discs even when the game needs a different emulator.
internal object PlayStationFolders {
    fun supportedSystem(
        folder: GameSystem?,
        extension: String,
    ): SystemID? = folder?.takeIf { extension.lowercase() in it.supportedExtensions }?.id

    private fun normalizeFolder(name: String): String =
        name
            .substringAfterLast(':')
            .trim()
            .lowercase()
            .replace(Regex("[_\\-]+"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()

    /** .xiso (and the common .xiso.iso double extension) only ever
     * means Original Xbox, so it identifies anywhere, no folder
     * gate and no whole-disc hashing needed. */
    fun isXboxImage(name: String): Boolean {
        val lower = name.lowercase()
        return lower.endsWith(".xiso") || lower.endsWith(".xiso.iso")
    }

    /** Plain reason an Xbox-looking disc did not become a game,
     * for the Last scan report instead of a silent miss. */
    fun xboxScanNotice(
        path: String?,
        name: String,
    ): String? {
        val extension = name.substringAfterLast('.', "").lowercase()
        if (extension !in setOf("iso", "chd", "xiso", "cue", "bin", "zip")) return null
        val parents =
            path
                ?.substringBeforeLast('/', "")
                ?.split('/')
                ?.map { normalizeFolder(it) }
                .orEmpty()
        if (parents.any { it in setOf("xbox 360", "xbox one", "xbox series x", "xbox series s") }) {
            return "$name: Xbox 360/One/Series is not supported; " +
                "Original Xbox games go in a folder named xbox"
        }
        val folder = systemForFile(path)
        if (folder?.id == SystemID.XBOX) {
            return if (extension in setOf("iso", "chd", "xiso")) {
                null
            } else {
                "$name: Original Xbox needs a .iso, .xiso or .chd disc image"
            }
        }
        if (extension in setOf("iso", "chd") && parents.any { "xbox" in it }) {
            return "$name: folder name not recognized as Original Xbox; " +
                "rename it to xbox (or og xbox / original xbox) and rescan"
        }
        return null
    }

    fun isRetiredFolder(path: String?): Boolean =
        path?.substringBeforeLast('/', "")?.split('/')?.any {
            normalizeFolder(it) in
                setOf(
                    "ps3",
                    "playstation 3",
                    "ps4",
                    "playstation 4",
                    "xbox 360",
                    "xbox one",
                    "xbox series x",
                    "xbox series s",
                )
        } == true

    fun systemForFile(path: String?): GameSystem? {
        if (isRetiredFolder(path)) return null
        val parent = path?.substringBeforeLast('/', "") ?: return null
        for (part in parent.split('/').asReversed()) {
            val name = normalizeFolder(part)
            val id =
                when (name) {
                    "ps1", "psx", "playstation", "playstation 1" -> SystemID.PSX
                    "ps2", "playstation 2" -> SystemID.PS2
                    "psp", "playstation portable" -> SystemID.PSP
                    "gamecube", "game cube", "gc", "ngc", "nintendo gamecube", "nintendo - gamecube",
                    "nintendo gamecube (gc)", "gamecube (gc)", "nintendo game cube",
                    -> SystemID.GAMECUBE
                    "segacd", "sega cd", "mega cd", "mega-cd", "scd" -> SystemID.SEGACD
                    // Exact folder names only: "dc" as a substring
                    // would false-positive half the library, and
                    // sdc (Dreamcast) must never collapse into
                    // scd (Sega CD).
                    "dreamcast", "sega dreamcast", "sdc", "dc" -> SystemID.DREAMCAST
                    // Exact folder names only: iso/chd are shared
                    // containers, the Xbox folder is the proof.
                    "xbox", "og xbox", "microsoft xbox", "original xbox", "xbox original" -> SystemID.XBOX
                    "sg 1000", "sg1000", "master system", "sms" -> SystemID.SMS
                    else -> continue
                }
            return GameSystem.findById(id.dbname)
        }
        return null
    }
}
