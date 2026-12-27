package com.pheremsicario.apexrgs.app.shared.game

import java.io.File

/** PPSSPP reads one CWCheat file per disc from the libretro save directory. */
internal object PspCheats {
    const val OPTION = "ppsspp_cheats"
    private const val MARKER = "// Managed by ApexRGS"
    private val id = Regex("[A-Z]{4}[0-9]{5}")

    fun update(
        saves: File,
        serial: String,
        codes: List<String>,
        reload: () -> Unit,
    ): Boolean {
        require(id.matches(serial))
        val directory = File(saves, "PSP/Cheats")
        val target = File(directory, "$serial.ini")
        if (target.exists()) {
            // Never let retro_cheat_reset truncate a user's own CWCheat file.
            if (!target.isFile || target.length() > 65536) return false
            val current = target.readText()
            if (current.trim('\uFEFF', ' ', '\r', '\n').isNotEmpty() &&
                !current.startsWith("$MARKER\n_S $serial\n")
            ) {
                return false
            }
        }
        val body =
            buildString {
                appendLine(MARKER)
                appendLine("_S $serial")
                codes.forEachIndexed { index, code ->
                    appendLine("_C1 ApexRGS ${index + 1}")
                    code.split('+').forEach { line ->
                        appendLine("_L $line")
                    }
                }
            }
        if (!directory.isDirectory && !directory.mkdirs()) return false
        val temp = File.createTempFile("apex-", ".tmp", directory)
        try {
            temp.writeText(body)
            // The pinned core's reset requests a reparse on its next emulation tick and
            // truncates the old file. Publish the full replacement before that tick.
            reload()
            return temp.renameTo(target)
        } finally {
            temp.delete()
        }
    }
}
