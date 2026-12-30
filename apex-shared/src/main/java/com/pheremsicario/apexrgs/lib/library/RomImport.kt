package com.pheremsicario.apexrgs.lib.library

import java.io.File
import java.io.InputStream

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
            SystemID.PSX to setOf("bin"),
            SystemID.DREAMCAST to setOf("bin", "raw"),
            SystemID.PS2_DISC to setOf("bin"),
        )

    fun allowedExtensions(system: GameSystem): Set<String> {
        val allowed =
            (system.supportedExtensions + system.uniqueExtensions)
                .map { it.lowercase() }
                .toMutableSet()
        allowed += companionExtensions[system.id].orEmpty()
        // Zipped ROMs scan for cartridge/disc systems alike; FBNeo
        // and MAME already list zip as their only format. PS2 also
        // accepts single-disc 7z in its folder (existing setup).
        allowed += "zip"
        if (system.id == SystemID.PS2_DISC) allowed += "7z"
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

    /**
     * Copy [open] into the system subfolder of [appRoms] under a collision-free name.
     * Returns the written file, or null when the extension does not
     * belong to [system] (nothing is written then).
     */
    fun copyToAppRoms(
        system: GameSystem,
        appRoms: File,
        fileName: String,
        open: () -> InputStream?,
    ): File? {
        val safeName = safeFileName(fileName)
        if (!isAllowed(system, safeName)) return null
        val directory = File(appRoms, SystemFolders.folderName(system.id))
        if (!directory.mkdirs() && !directory.isDirectory) return null
        val target = collisionFree(directory, safeName)
        val input = open() ?: return null
        input.use { source ->
            target.outputStream().use { sink -> source.copyTo(sink) }
        }
        return target
    }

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

    private fun collisionFree(
        directory: File,
        fileName: String,
    ): File {
        val safeName = safeFileName(fileName)
        var candidate = File(directory, safeName)
        if (!candidate.exists()) return candidate
        val stem = safeName.substringBeforeLast('.', safeName)
        val extension = safeName.substringAfterLast('.', "")
        var index = 2
        while (candidate.exists()) {
            val name = if (extension.isEmpty()) "$stem ($index)" else "$stem ($index).$extension"
            candidate = File(directory, name)
            index++
        }
        return candidate
    }
}
