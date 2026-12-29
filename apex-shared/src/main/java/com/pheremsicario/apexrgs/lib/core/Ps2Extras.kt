package com.pheremsicario.apexrgs.lib.core

import com.pheremsicario.apexrgs.lib.controller.ControllerTypePrefs
import java.io.File
import java.io.IOException
import java.nio.ByteBuffer
import java.nio.ByteOrder

object Ps2Extras {
    val ratings = listOf("Unrated", "Playable", "Issues", "Does not boot")

    fun ratingKey(uri: String) = "ps2_rating_${ControllerTypePrefs.hashKey(uri)}"

    fun releaseKey(uri: String) = "ps2_release_${ControllerTypePrefs.hashKey(uri)}"

    const val AUTO_BIOS = "ps2_auto_region"
    const val WIDESCREEN = "armsx2_widescreen_patches"
    const val DEINTERLACE = "armsx2_no_interlacing_patches"
    const val MAX_IMPORT = 256 * 1024
    const val MAX_GROUPS = 256

    data class Cheat(val name: String, val lines: List<String>)

    private val metadata = setOf("gametitle", "comment", "author", "description")
    private val spacing = Regex("""\s+""")
    val patchPattern =
        Regex(
            """(?i)patch=[012],(EE|IOP),[0-9a-f]{1,8},(byte|short|word|double|extended),[0-9a-f]{1,16}""",
        )
    private val crcPattern = Regex("[0-9A-F]{8}")

    fun releases(value: String?): List<String> =
        value.orEmpty().split(',').takeIf { it.all(crcPattern::matches) }.orEmpty()

    fun parse(
        text: String,
        mergeRepeatedNames: Boolean = false,
    ): List<Cheat> {
        require(text.length <= MAX_IMPORT)
        val entries = linkedMapOf<String, MutableList<String>>()
        var group = "Ungrouped patches"
        for (raw in text.lineSequence()) {
            val line = raw.substringBefore("//").trim()
            when {
                line.isEmpty() || line.startsWith('#') || line.startsWith(';') -> continue
                line.startsWith('[') && line.endsWith(']') -> {
                    group = line.drop(1).dropLast(1).trim()
                    require(group.length in 1..160)
                    // Different variants can have identical labels. Only old imports grouped them together.
                    if (!mergeRepeatedNames) {
                        val label = group
                        var number = 2
                        while (group in entries) {
                            val suffix = " (${number++})"
                            group = label.take(160 - suffix.length) + suffix
                        }
                    }
                }
                line.substringBefore('=').trim().lowercase() in metadata -> continue
                else -> {
                    val code = line.replace(spacing, "")
                    require(patchPattern.matches(code)) { "Unsupported PNACH line" }
                    entries.getOrPut(group) { mutableListOf() }.add(code)
                    require(entries.size <= MAX_GROUPS)
                }
            }
        }
        require(entries.isNotEmpty())
        return entries.map { Cheat(it.key, it.value) }
    }

    fun codeKey(crc: String) = "ps2_pnach_$crc"

    fun enabledKey(crc: String) = "ps2_enabled_$crc"

    // ARMSX2 reads unlabelled PNACH lines at boot and ignores retro_cheat_set.
    fun stage(
        root: File,
        crc: String,
        codes: List<String>,
    ): Boolean {
        require(crcPattern.matches(crc))
        val target = File(root, "pcsx2/cheats/${crc}_ApexRGS.pnach")
        val active = codes.flatMap { it.lines() }
        require(active.all(patchPattern::matches))
        if (active.isEmpty()) {
            if (target.exists() && !target.delete()) throw IOException("Cannot disable PS2 cheats")
            return false
        }
        val folder = requireNotNull(target.parentFile)
        folder.mkdirs()
        val tmp = File.createTempFile("apex", ".tmp", folder)
        try {
            tmp.writeText(active.joinToString("\n", postfix = "\n"))
            if (!tmp.renameTo(target)) throw IOException("Cannot prepare PS2 cheats")
        } finally {
            tmp.delete()
        }
        return true
    }

    // The engine accepts length + zip. Don't retain or compress the unused tail of a 68 MiB buffer.
    fun compactState(bytes: ByteArray): ByteArray {
        require(bytes.size >= 12)
        val length = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN).long
        require(length in 4L..(bytes.size - 8).toLong())
        require(bytes[8] == 0x50.toByte() && bytes[9] == 0x4b.toByte())
        return bytes.copyOf(8 + length.toInt())
    }
}
