package com.pheremsicario.apexrgs.lib.library

// ISO headers and serials can look like PS1 discs even when the game needs a different emulator.
internal object PlayStationFolders {
    fun supportedSystem(
        folder: GameSystem?,
        extension: String,
    ): SystemID? = folder?.takeIf { extension.lowercase() in it.supportedExtensions }?.id

    val ps2Names =
        setOf(
            "ps2", "playstation 2", "ps2 games", "playstation 2 games", "ps2 roms", "playstation 2 roms",
            "sony - playstation 2", "sony playstation 2", "playstation 2 (ps2)",
        )

    fun isRetiredFolder(path: String?): Boolean =
        path?.substringBeforeLast('/', "")?.split('/')?.any {
            val name = it.substringAfterLast(':').trim().lowercase()
            name in ps2Names || name in setOf("ps3", "playstation 3", "ps4", "playstation 4")
        } == true

    fun systemForFile(path: String?): GameSystem? {
        if (isRetiredFolder(path)) return null
        val parent = path?.substringBeforeLast('/', "") ?: return null
        for (part in parent.split('/').asReversed()) {
            val name = part.substringAfterLast(':').trim().lowercase()
            val id =
                when (name) {
                    "ps1", "psx", "playstation", "playstation 1" -> SystemID.PSX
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
                    "sg-1000", "sg1000", "master system", "sms" -> SystemID.SMS
                    else -> continue
                }
            return GameSystem.findById(id.dbname)
        }
        return null
    }
}
