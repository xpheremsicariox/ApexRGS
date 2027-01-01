package com.pheremsicario.apexrgs.lib.storage

/**
 * Shared checks for every archive the user hands the app (ROM packs,
 * BIOS bundles, backups). Archive entry names are never trusted as
 * paths: callers flatten to a catalog/staging name, and anything
 * harmful, escaping, or bomb-shaped is blocked and reported instead
 * of landing on disk.
 */
object ArchiveSafety {
    /** Executables, scripts, and code containers that never belong in game/BIOS/backup data. */
    val harmfulExtensions: Set<String> =
        setOf(
            "exe",
            "dll",
            "bat",
            "cmd",
            "ps1",
            "sh",
            "apk",
            "jar",
            "scr",
            "com",
            "vbs",
            "js",
            "msi",
            "dex",
            "so",
            "elf",
        )

    /** Disc companion files that travel with a cue/gdi sheet and must stay importable. */
    val sidecarExtensions: Set<String> = setOf("cue", "gdi", "m3u", "sbi", "bin", "img", "raw")

    fun extensionOf(name: String): String =
        name
            .substringAfterLast('/')
            .substringAfterLast('\\')
            .substringAfterLast('.', "")
            .lowercase()

    fun isHarmful(name: String): Boolean = extensionOf(name) in harmfulExtensions

    /**
     * True when an entry name tries to leave the destination folder:
     * absolute paths, drive/UNC prefixes, `..` segments (either slash
     * style), control characters, or a symlink-style `name -> target`
     * label. ZIP streams expose no unix mode, so symlink entries are
     * caught by name here and by reparse-point attributes where the
     * format provides them (7z); destinations are always flattened or
     * canonical-checked by callers regardless.
     */
    fun hasUnsafePath(path: String): Boolean {
        if (path.isBlank() || path.any { it.isISOControl() }) return true
        val normalized = path.replace('\\', '/')
        if (normalized.startsWith("/") || normalized.startsWith("//")) return true
        if (normalized.length >= 2 && normalized[1] == ':' && normalized[0].isLetter()) return true
        if (" -> " in normalized) return true
        return normalized.split('/').any { it == ".." }
    }

    /** Zip-bomb shape: a large expansion from a tiny compressed payload. */
    fun exceedsRatio(
        expandedBytes: Long,
        compressedBytes: Long,
    ): Boolean =
        expandedBytes > 100L * 1024 * 1024 &&
            compressedBytes > 0 &&
            compressedBytes < expandedBytes / 100
}

/** Plain kept/removed/blocked accounting for one import, shown to the user as-is. */
data class ImportReport(
    val kept: List<String> = emptyList(),
    val removedUnnecessary: List<String> = emptyList(),
    val blockedHarmful: List<String> = emptyList(),
) {
    val keptCount: Int get() = kept.size
    val removedCount: Int get() = removedUnnecessary.size
    val blockedCount: Int get() = blockedHarmful.size

    fun summary(): String = "Kept $keptCount file(s), removed $removedCount unnecessary, blocked $blockedCount harmful."

    operator fun plus(other: ImportReport): ImportReport =
        ImportReport(
            kept + other.kept,
            removedUnnecessary + other.removedUnnecessary,
            blockedHarmful + other.blockedHarmful,
        )
}
