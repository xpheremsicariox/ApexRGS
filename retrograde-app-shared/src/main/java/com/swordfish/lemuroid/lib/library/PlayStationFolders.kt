package com.swordfish.lemuroid.lib.library

// ISO headers and serials can look like PS1 discs even when the game needs a different emulator.
internal object PlayStationFolders {
    fun supportedSystem(
        folder: GameSystem?,
        extension: String,
    ): SystemID? = folder?.takeIf { extension.lowercase() in it.supportedExtensions }?.id

    fun systemForFile(path: String?): GameSystem? {
        val parent = path?.substringBeforeLast('/', "") ?: return null
        for (part in parent.split('/').asReversed()) {
            val id =
                when (part.substringAfterLast(':').lowercase()) {
                    "ps1", "psx", "playstation", "playstation 1" -> SystemID.PSX
                    "ps2", "playstation 2" -> SystemID.PS2
                    "ps3", "playstation 3" -> SystemID.PS3
                    "psp", "playstation portable" -> SystemID.PSP
                    else -> continue
                }
            return GameSystem.findById(id.dbname)
        }
        return null
    }
}
