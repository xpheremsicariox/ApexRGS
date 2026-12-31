package com.pheremsicario.apexrgs.lib.library

import java.io.File

enum class RomFamily {
    NINTENDO,
    PLAYSTATION,
    OTHER,
    ;

    companion object {
        fun forSystem(id: SystemID): RomFamily =
            when (id) {
                SystemID.NES, SystemID.SNES, SystemID.N64, SystemID.GAMECUBE,
                SystemID.GB, SystemID.GBC, SystemID.GBA,
                -> NINTENDO
                SystemID.PSX, SystemID.PS2_DISC, SystemID.PSP -> PLAYSTATION
                else -> OTHER
            }
    }
}

/**
 * In-app per-system ROM import: the app owns a ROM folder for every
 * system (all systems need ROMs) and copies user-picked files into
 * it. Extension is validated against that system so a wrong-system
 * file is rejected with a clear message instead of landing in the
 * wrong folder and never scanning. ROMs are always user-supplied;
 * nothing here bundles or downloads games.
 */
object RomImport {
    /** Companion track files that travel with a disc cue/gdi sheet. */
    private val companionExtensions: Map<SystemID, Set<String>> =
        mapOf(
            SystemID.SEGACD to setOf("bin"),
            SystemID.PSX to setOf("bin", "img"),
            SystemID.DREAMCAST to setOf("bin", "raw"),
            SystemID.PS2_DISC to setOf("bin", "img"),
        )

    fun allowedExtensions(system: GameSystem): Set<String> {
        val allowed =
            (system.supportedExtensions + system.uniqueExtensions)
                .map { it.lowercase() }
                .toMutableSet()
        allowed += companionExtensions[system.id].orEmpty()
        allowed += "zip"
        if (RomFamily.forSystem(system.id) == RomFamily.PLAYSTATION) {
            allowed += "7z"
            allowed += "raw"
        }
        return allowed
    }

    fun isAllowed(
        system: GameSystem,
        fileName: String,
    ): Boolean {
        val extension = fileName.substringAfterLast('.', "").lowercase()
        return extension.isNotEmpty() && extension in allowedExtensions(system)
    }

    /** Strip any path a picker/provider hands back; keep the name only. */
    fun safeFileName(fileName: String): String =
        fileName
            .substringAfterLast('/')
            .substringAfterLast('\\')
            .trim()
            .ifEmpty { "game" }

    /** Only files in app storage may be removed, even with a legacy write grant. */
    fun ownsFile(
        appRoms: File,
        file: File,
    ): Boolean =
        runCatching {
            val root = appRoms.canonicalFile
            val target = file.canonicalFile
            target != root && target.startsWith(root)
        }.getOrDefault(false)
}
