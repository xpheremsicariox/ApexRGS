package com.pheremsicario.apexrgs.app.shared.game

import java.io.InputStream
import java.util.zip.ZipInputStream

/** Dolphin's libretro interface looks up a complete code in its loaded INI by exact text. */
internal object DolphinCheats {
    private val releasePattern = Regex("[A-Z0-9]{6}r[0-9]{1,3}")

    fun catalog(
        release: String,
        archive: InputStream,
    ): List<CheatEntry> =
        ZipInputStream(archive.buffered()).use { zip ->
            require(releasePattern.matches(release))
            val names = listOf(release.take(3), release.take(6), release).map { "GameSettings/$it.ini" }
            val files = mutableMapOf<String, String>()
            while (true) {
                val entry = zip.nextEntry ?: break
                if (entry.name in names) {
                    CheatCatalogParser.read(zip)?.let { files[entry.name] = it }
                }
            }
            names.mapNotNull(files::get).flatMap(::parse)
                .distinctBy { it.code }
                .take(CheatLibrary.MAX_ENTRIES)
        }

    private fun parse(text: String): List<CheatEntry> {
        val entries = mutableListOf<CheatEntry>()
        var section = ""
        var name = ""
        val lines = mutableListOf<String>()
        var valid = true

        fun finish() {
            val code = lines.joinToString("\n")
            if (valid && name.isNotBlank() && lines.isNotEmpty() && CheatFormat.GAMECUBE.parseEntry(code) != null) {
                entries.add(CheatEntry(name.take(CheatLibrary.MAX_NAME), code, source = CheatEntry.SOURCE_DOLPHIN))
            }
            name = ""
            lines.clear()
            valid = true
        }

        for (raw in text.removePrefix("\uFEFF").lineSequence()) {
            val line = raw.trim()
            when {
                line.startsWith('[') -> {
                    finish()
                    section = line
                }
                section != "[ActionReplay]" && section != "[Gecko]" -> continue
                line.startsWith('$') -> {
                    finish()
                    name = line.drop(1).trim()
                }
                line.isEmpty() || line.first() in "#;*" -> continue
                name.isBlank() || !valid -> continue
                lines.size >= CheatFormat.MAX_CATALOG_LINES -> valid = false
                section == "[ActionReplay]" -> lines.add(line.substringBefore('#').trim().uppercase())
                else -> lines.add(line)
            }
        }
        finish()
        return entries
    }

    fun restore(
        saved: CheatLibrary,
        catalog: List<CheatEntry>,
    ): CheatLibrary {
        val previous = saved.entries.associateBy { it.code }
        return CheatLibrary(
            saved.enabled,
            catalog.map { entry ->
                val old = previous[entry.code]
                entry.copy(enabled = old?.enabled == true, favorite = old?.favorite == true)
            },
        )
    }
}
