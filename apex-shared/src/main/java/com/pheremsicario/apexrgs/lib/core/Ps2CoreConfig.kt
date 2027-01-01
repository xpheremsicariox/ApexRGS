package com.pheremsicario.apexrgs.lib.core

import java.io.File

/**
 * The ARMSX2 core draws its PCSX2 unsafe-settings warning box over the game
 * whenever a preset writes non-default values (EE cycle, blending, hardware
 * download, dithering...). Those values are chosen by this app, so the
 * warning is noise. PCSX2 gates it on WarnAboutUnsafeSettings in its ini
 * and draws it as a keyed OSD message under OsdShowMessages. The first
 * suppression attempt (WarnAboutUnsafeSettings only, three paths under
 * the system dir) still showed the box on device, so merge BOTH keys
 * into every plausible config location under both the system and save
 * directories the core is handed, without touching anything else.
 * Which route the bundled core honors is phone-unproven; the preset
 * bundles also avoid the warning-only values where speed allows.
 */
object Ps2CoreConfig {
    const val SECTION = "EmuCore"
    const val KEY = "WarnAboutUnsafeSettings"

    /** Plausible PCSX2 ini locations relative to a core root dir. */
    val candidates =
        listOf(
            "pcsx2/inis/PCSX2.ini",
            "pcsx2/PCSX2.ini",
            "inis/PCSX2.ini",
            "PCSX2.ini",
            "armsx2/inis/PCSX2.ini",
            "armsx2/pcsx2/inis/PCSX2.ini",
        )

    /** Section to key pairs merged into every candidate ini. */
    val keys =
        listOf(
            SECTION to KEY,
            "EmuCore/GS" to "OsdShowMessages",
        )

    /** Returns ini text with every [keys] entry false, preserving all other lines. */
    fun merge(existing: String): String = keys.fold(existing) { text, (section, key) -> mergeKey(text, section, key) }

    private fun mergeKey(
        existing: String,
        section: String,
        key: String,
    ): String {
        val lines = if (existing.isBlank()) mutableListOf() else existing.lines().toMutableList()
        var sectionStart = -1
        var sectionEnd = lines.size
        var keyLine = -1
        lines.forEachIndexed { index, raw ->
            val line = raw.trim()
            if (line.startsWith("[") && line.endsWith("]")) {
                if (sectionStart >= 0 && sectionEnd == lines.size) sectionEnd = index
                if (line.equals("[$section]", ignoreCase = true)) {
                    sectionStart = index
                    sectionEnd = lines.size
                }
            } else if (
                sectionStart >= 0 &&
                index < sectionEnd &&
                line.substringBefore('=').trim().equals(key, ignoreCase = true) &&
                line.contains('=')
            ) {
                keyLine = index
            }
        }
        if (keyLine >= 0) {
            lines[keyLine] = "$key = false"
        } else if (sectionStart >= 0) {
            lines.add(sectionStart + 1, "$key = false")
        } else {
            if (lines.isNotEmpty() && lines.last().isNotBlank()) lines.add("")
            lines.add("[$section]")
            lines.add("$key = false")
        }
        return lines.joinToString("\n").trimEnd('\n') + "\n"
    }

    /**
     * Writes the merged config to each candidate under every root
     * the core is handed (system and save directories); returns
     * paths written, for the launch log.
     */
    fun suppressUnsafeWarnings(vararg roots: File): List<File> =
        roots.flatMap { root ->
            candidates.mapNotNull { relative ->
                runCatching {
                    val file = File(root, relative)
                    file.parentFile?.mkdirs()
                    val existing = if (file.isFile) file.readText() else ""
                    val merged = merge(existing)
                    if (merged != existing) file.writeText(merged)
                    file
                }.getOrNull()
            }
        }
}
