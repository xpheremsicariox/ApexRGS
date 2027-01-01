package com.pheremsicario.apexrgs.lib.backup

// App-owned copies move between package directories. Never rewrite a folder inside the game path.
internal fun previousGameKeys(
    current: String,
    packageName: String,
): List<String> {
    val directory = "/Android/data/$packageName/files/roms/"
    if (directory !in current) return emptyList()
    return listOf("com.pheremsicario.apexrgs.debug", "com.swordfish.lemuroid.debug", "com.pheremsicario.apexrgs")
        .filterNot { it == packageName }
        .map { current.replaceFirst(directory, "/Android/data/$it/files/roms/") }
}
