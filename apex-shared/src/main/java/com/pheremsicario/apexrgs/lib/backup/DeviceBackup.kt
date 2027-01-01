package com.pheremsicario.apexrgs.lib.backup

import android.content.Context
import android.net.Uri
import com.pheremsicario.apexrgs.lib.bios.BiosManager
import com.pheremsicario.apexrgs.lib.bios.Ps2BiosStore
import com.pheremsicario.apexrgs.lib.bios.apexPs2Bios
import com.pheremsicario.apexrgs.lib.bios.identifyFirmware
import com.pheremsicario.apexrgs.lib.bios.importKnownFirmware
import com.pheremsicario.apexrgs.lib.core.Ps2MemoryCards
import com.pheremsicario.apexrgs.lib.library.SystemFolders
import com.pheremsicario.apexrgs.lib.preferences.SharedPreferencesHelper
import com.pheremsicario.apexrgs.lib.storage.ArchiveSafety
import com.pheremsicario.apexrgs.lib.storage.DirectoriesManager
import com.pheremsicario.apexrgs.touchinput.radial.settings.TouchControllerSettingsManager
import java.io.File
import java.util.Properties
import java.util.UUID

/** Never copy a database, URI grant, account, executable or raw preferences directory across app IDs. */
class DeviceBackup(
    private val context: Context,
) {
    private val dirs = DirectoriesManager(context)
    private val external = checkNotNull(context.getExternalFilesDir(null))
    private val system = dirs.getSystemDirectory()
    private val work = File(context.cacheDir, "transfer-" + UUID.randomUUID())
    private val options = File(work, "settings/preferences")
    private val bios = File(work, "bios")
    private val cards = File(work, "cards")
    private val catalog = BiosManager.SUPPORTED_BIOS
    private val preferences = SharedPreferencesHelper.getSharedPreferences(context)
    private val roots =
        mapOf(
            "saves" to dirs.getSavesDirectory(),
            "save-backups" to dirs.getSaveBackupsDirectory(),
            "states" to dirs.getStatesDirectory(),
            "state-previews" to dirs.getStatesPreviewDirectory(),
            "roms" to dirs.getInternalRomsDirectory(),
            "covers" to File(external, "custom-covers"),
            "settings" to requireNotNull(options.parentFile),
            "bios" to bios,
            "cards" to cards,
        )

    private var archive: TransferArchive? = null
    private var phase = "Opening backup"
    val step: String get() = archive?.step ?: phase

    fun run(
        uri: Uri,
        restore: Boolean,
        includeGames: Boolean,
        checkActive: () -> Unit = {},
        progress: (String, Long) -> Unit,
    ): TransferArchive.Result {
        try {
            val resolver = context.contentResolver
            phase = if (restore) "Opening backup" else "Creating backup"
            val selected = roots.filterKeys { restore || includeGames || it != "roms" }
            val transfer = TransferArchive(selected, ::validate, checkActive) { progress(step, it) }
            if (restore) {
                archive = transfer
                val result = transfer.restore(checkNotNull(resolver.openInputStream(uri)), includeGames)
                archive = null
                return result.copy(skipped = result.skipped + restoreExtras())
            }
            collectExtras()
            val written = transfer.write(checkNotNull(resolver.openOutputStream(uri, "w")))
            phase = "Verifying saved backup"
            val verified = transfer.verify(checkNotNull(resolver.openInputStream(uri)))
            // Harmful files blocked at write time are not in the ZIP to verify.
            check(verified == written.copy(blocked = verified.blocked))
            return verified.copy(blocked = written.blocked)
        } finally {
            work.deleteRecursively()
        }
    }

    private fun collectExtras() {
        bios.mkdirs()
        catalog.groupBy { it.libretroFileName }.forEach { (name, variants) ->
            val source = File(system, name)
            if (identifyFirmware(source, variants) != null) source.copyTo(File(bios, name))
        }
        if (Ps2BiosStore(system).active() != null) File(system, "apexps2.bin").copyTo(File(bios, "apexps2.bin"))
        val memory = Ps2MemoryCards(system)
        cards.mkdirs()
        for (slot in 1..2) {
            if (memory.size(slot) > 0) File(cards, "$slot.ps2").outputStream().use { memory.export(slot, it) }
        }
        val settings = Properties()
        for ((key, value) in preferences.all) {
            if (type(key) != null && value != null) settings.setProperty(key, value.toString())
        }
        options.parentFile?.mkdirs()
        options.outputStream().use { settings.store(it, "ApexRGS") }
    }

    private fun validate(
        path: String,
        file: File,
    ) {
        val name = path.substringAfter('/')
        when (path.substringBefore('/')) {
            "bios" -> {
                val variants =
                    if (name == "apexps2.bin") apexPs2Bios else catalog.filter { it.libretroFileName == name }
                require(identifyFirmware(file, variants) != null)
            }
            "cards" -> {
                require(name == "1.ps2" || name == "2.ps2")
                Ps2MemoryCards(system).validate(file)
            }
            "settings" -> {
                require(name == "preferences" && file.length() <= 8L * 1024 * 1024)
                readSettings(file)
            }
            else -> require(fileIsData(name))
        }
    }

    private fun fileIsData(name: String) =
        !ArchiveSafety.isHarmful(name) &&
            name.substringAfterLast('.').lowercase() != "odex"

    private fun restoreExtras(): Int {
        phase = "Installing PS2 memory cards"
        var skipped = 0
        val memory = Ps2MemoryCards(system)
        for (slot in 1..2) {
            val file = File(cards, "$slot.ps2")
            if (!file.isFile) continue
            if (memory.size(slot) > 0) skipped++ else file.inputStream().use { memory.install(slot, it) }
        }
        phase = "Installing BIOS files"
        val active = identifyFirmware(File(bios, "apexps2.bin"), apexPs2Bios)
        if (active != null && !File(system, "apexps2.bin").exists()) {
            File(bios, "apexps2.bin").copyTo(File(system, "apexps2.bin"))
            check(identifyFirmware(File(system, "apexps2.bin"), apexPs2Bios) != null) {
                "Restored PS2 BIOS did not verify"
            }
        }
        for (file in bios.listFiles().orEmpty()) {
            if (file.name == "apexps2.bin") continue
            if (File(system, file.name).exists()) {
                skipped++
                continue
            }
            val variants = catalog.filter { it.libretroFileName == file.name }
            check(importKnownFirmware(system, variants, file.inputStream(), true))
            check(identifyFirmware(File(system, file.name), variants) != null) {
                "Restored BIOS did not verify: ${file.name}"
            }
        }
        phase = "Restoring settings"
        if (options.isFile) {
            var changed = false
            val written = mutableMapOf<String, String>()
            val edit = preferences.edit()
            val settings = readSettings(options)
            val mapped = if (settings.keys.any { "_game_" in it }) movedGameKeys() else emptyMap()
            for ((original, value) in settings) {
                val suffix = original.substringAfterLast("_game_", "")
                val key = mapped[suffix]?.let { original.removeSuffix(suffix) + it } ?: original
                if (preferences.contains(key)) {
                    skipped++
                    continue
                }
                changed = true
                written[key] = value
                when (type(key)) {
                    "bool" -> edit.putBoolean(key, value.toBooleanStrict())
                    "int" -> edit.putInt(key, value.toInt())
                    "text" -> edit.putString(key, value)
                }
            }
            if (changed) {
                check(edit.commit())
                // Read back what was committed; a silent drop must not pass as restored.
                for ((key, value) in written) {
                    check(preferences.all[key]?.toString() == value) {
                        "Restored setting did not verify: $key"
                    }
                }
            }
        }
        return skipped
    }

    // Touch layouts use a hash of the system and file URI. App-owned ROMs change URI with the app ID.
    private fun movedGameKeys(): Map<String, String> {
        val result = mutableMapOf<String, String>()
        val root = roots.getValue("roms")
        for (file in root.walkTopDown().filter { it.isFile }) {
            val id = SystemFolders.systemForPath(file.parent)?.dbname ?: continue
            val current = "$id|${Uri.fromFile(file)}"
            val target = TouchControllerSettingsManager.hashKey(current)
            for (old in previousGameKeys(current, context.packageName)) {
                result[TouchControllerSettingsManager.hashKey(old)] = target
            }
        }
        return result
    }

    private fun readSettings(file: File): Map<String, String> {
        val props = Properties()
        file.inputStream().use { props.load(it) }
        return props.stringPropertyNames().associateWith { key ->
            val value = props.getProperty(key)
            when (type(key)) {
                "bool" -> value.toBooleanStrict()
                "int" -> value.toInt()
                "text" -> require(value.length <= 1024 * 1024)
                else -> error("Unexpected preference")
            }
            value
        }
    }

    private fun type(key: String): String? =
        when (key) {
            "autosave", "game_battery_saver", "performance_mode", "enable_immersive_mode", "hd_mode",
            "immediate_touch", "prefer_60hz", "mute_fast_forward", "low_latency_audio", "enable_rumble",
            "quiet_game_boost", "game_sound_enabled", "enable_device_rumble",
            "show_fps_osd", "quick_actions", "ps2_auto_region",
            -> "bool"
            "apex_game_menu_colors", "apex_vibration_strength", "hd_mode_quality", "game_volume" -> "int"
            "game_display_size", "game_layout_mode", "viewport_alignment", "haptic_feedback_mode",
            "shader_filter_0", "apex_quick_menu_side",
            -> "text"
            else -> if (key.matches(Regex("touch_controller_(settings|feel|presets)_[a-zA-Z0-9_]+"))) "text" else null
        }
}
