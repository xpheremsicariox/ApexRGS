package com.pheremsicario.apexrgs.lib.core

import java.io.File

/**
 * The ARMSX2 core draws its PCSX2 unsafe-settings warning box over the game
 * whenever a preset writes non-default values (EE cycle, blending, hardware
 * download, dithering...). Those values are chosen by this app, so the
 * warning is noise. PCSX2 gates it on WarnAboutUnsafeSettings in its ini;
 * merge that one key into every plausible config location under the core
 * system directory without touching anything else the user/core saved.
 * Other OSD messages stay on.
 */
object Ps2CoreConfig {
    const val SECTION = "EmuCore"
    const val KEY = "WarnAboutUnsafeSettings"

    /** Plausible PCSX2 ini locations relative to the ARMSX2 system dir. */
    val candidates =
        listOf(
            "pcsx2/inis/PCSX2.ini",
            "pcsx2/PCSX2.ini",
            "inis/PCSX2.ini",
        )

    /** Returns ini text with [KEY]=false inside [SECTION], preserving all other lines. */
    fun merge(existing: String): String {
        val lines = if (existing.isBlank()) mutableListOf() else existing.lines().toMutableList()
        var sectionStart = -1
        var sectionEnd = lines.size
        var keyLine = -1
        lines.forEachIndexed { index, raw ->
            val line = raw.trim()
            if (line.startsWith("[") && line.endsWith("]")) {
                if (sectionStart >= 0 && sectionEnd == lines.size) sectionEnd = index
                if (line.equals("[$SECTION]", ignoreCase = true)) {
                    sectionStart = index
                    sectionEnd = lines.size
                }
            } else if (
                sectionStart >= 0 &&
                index < sectionEnd &&
                line.substringBefore('=').trim().equals(KEY, ignoreCase = true) &&
                line.contains('=')
            ) {
                keyLine = index
            }
        }
        if (keyLine >= 0) {
            lines[keyLine] = "$KEY = false"
        } else if (sectionStart >= 0) {
            lines.add(sectionStart + 1, "$KEY = false")
        } else {
            if (lines.isNotEmpty() && lines.last().isNotBlank()) lines.add("")
            lines.add("[$SECTION]")
            lines.add("$KEY = false")
        }
        return lines.joinToString("\n").trimEnd('\n') + "\n"
    }

    /** Writes the merged config to each candidate; returns paths written. */
    fun suppressUnsafeWarnings(systemDirectory: File): List<File> =
        candidates.mapNotNull { relative ->
            runCatching {
                val file = File(systemDirectory, relative)
                file.parentFile?.mkdirs()
                val existing = if (file.isFile) file.readText() else ""
                val merged = merge(existing)
                if (merged != existing) file.writeText(merged)
                file
            }.getOrNull()
        }
}
