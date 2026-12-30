package com.pheremsicario.apexrgs.lib.library

// ISO headers and serials can look like PS1 discs even when the game needs a different emulator.
// Per-system folder aliases for every system live in SystemFolders; this
// object keeps the retired-console guard (PS2 discs take the exclusive
// Ps2DiscProbe path, PS3/PS4 are unsupported) and the extension gate.
internal object PlayStationFolders {
    fun supportedSystem(
        folder: GameSystem?,
        extension: String,
    ): SystemID? = folder?.takeIf { extension.lowercase() in it.supportedExtensions + it.uniqueExtensions }?.id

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
        val id = SystemFolders.systemForPath(path) ?: return null
        return GameSystem.findById(id.dbname)
    }
}
