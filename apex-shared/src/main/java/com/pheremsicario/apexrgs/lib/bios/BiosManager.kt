package com.pheremsicario.apexrgs.lib.bios

import com.pheremsicario.apexrgs.common.files.safeDelete
import com.pheremsicario.apexrgs.common.kotlin.associateByNotNull
import com.pheremsicario.apexrgs.lib.library.SystemCoreConfig
import com.pheremsicario.apexrgs.lib.library.SystemFolders
import com.pheremsicario.apexrgs.lib.library.SystemID
import com.pheremsicario.apexrgs.lib.library.db.entity.Game
import com.pheremsicario.apexrgs.lib.storage.DirectoriesManager
import com.pheremsicario.apexrgs.lib.storage.StorageFile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import timber.log.Timber
import java.io.File
import java.io.IOException
import java.io.InputStream

class BiosManager(private val directoriesManager: DirectoriesManager) {
    private val crcLookup = SUPPORTED_BIOS.associateByNotNull { it.externalCRC32 }
    private val names =
        SUPPORTED_BIOS.flatMap { listOfNotNull(it.libretroFileName, it.externalName) }
            .map { it.lowercase() }.toSet()

    suspend fun importFirmware(open: () -> InputStream?): Boolean =
        withContext(Dispatchers.IO) {
            ensureBiosFolders()
            importKnownFirmware(
                directoriesManager.getSystemDirectory(),
                SUPPORTED_BIOS,
                open() ?: throw IOException("Cannot open firmware"),
                manual = true,
            )
        }

    /**
     * In-app per-system BIOS setup, mirroring PS2: the app owns
     * `system/bios/<system>/` for every system that cannot boot
     * without BIOS (Lynx, Sega CD, PS2) and creates it itself.
     * The user never makes folders by hand; they pick a file in
     * Settings > BIOS and firmware and it lands here (mirrored to
     * the core system directory the cores actually read).
     */
    fun biosFolder(systemID: SystemID): File =
        File(directoriesManager.getSystemDirectory(), "bios/${SystemFolders.folderName(systemID)}")

    fun ensureBiosFolders(): Map<SystemID, File> =
        SystemFolders.BIOS_REQUIRED_SYSTEMS.associateWith { systemID ->
            biosFolder(systemID).apply { mkdirs() }
        }

    /** Required BIOS sections for the settings screen, PS2-style. */
    fun requiredBiosSections(): List<RequiredBiosSection> =
        SystemFolders.BIOS_REQUIRED_SYSTEMS.map { systemID ->
            RequiredBiosSection(
                systemID = systemID,
                folderPath = "system/bios/${SystemFolders.folderName(systemID)}/",
                romFolder = "${SystemFolders.folderName(systemID)}/",
                requiredFileNames =
                    SUPPORTED_BIOS.filter { it.systemID == systemID }
                        .map { it.libretroFileName }.distinct(),
            )
        }

    /**
     * Import one system's BIOS from the settings picker. Only that
     * system's catalog is accepted, checksum-validated, and the
     * file is copied into its app-managed per-system folder.
     */
    suspend fun importFirmwareForSystem(
        systemID: SystemID,
        open: () -> InputStream?,
    ): Boolean =
        withContext(Dispatchers.IO) {
            ensureBiosFolders()
            val catalog = SUPPORTED_BIOS.filter { it.systemID == systemID }
            if (catalog.isEmpty()) return@withContext false
            importKnownFirmware(
                directoriesManager.getSystemDirectory(),
                catalog,
                open() ?: throw IOException("Cannot open firmware"),
                manual = true,
                mirrorDirectory = biosFolder(systemID),
            )
        }

    data class RequiredBiosSection(
        val systemID: SystemID,
        val folderPath: String,
        val romFolder: String,
        val requiredFileNames: List<String>,
    )

    suspend fun importPs1Bios(open: () -> InputStream?): Boolean =
        withContext(Dispatchers.IO) {
            val system = directoriesManager.getSystemDirectory()
            Ps1Bios.importFile(system, SUPPORTED_BIOS, open() ?: throw IOException("Cannot open PS1 BIOS"))
        }

    suspend fun selectPs2Bios(bios: Bios): Boolean =
        withContext(Dispatchers.IO) {
            Ps2BiosStore(directoriesManager.getSystemDirectory()).select(bios)
        }

    suspend fun deleteBios(bios: Bios): Boolean =
        withContext(Dispatchers.IO) {
            val system = directoriesManager.getSystemDirectory()
            val deleted =
                if (bios.systemID == SystemID.PS2_DISC) {
                    Ps2BiosStore(system).delete(bios)
                } else {
                    deleteBiosFile(system, SUPPORTED_BIOS, bios)
                }
            if (deleted && bios.systemID in SystemFolders.BIOS_REQUIRED_SYSTEMS) {
                File(biosFolder(bios.systemID), bios.libretroFileName).safeDelete()
            }
            deleted
        }

    /**
     * Flycast expects BIOS/VMU under system/dc/. Stage a
     * user-imported dc_boot.bin there; absent/invalid source
     * prunes the staged copy so HLE (reios) takes over instead
     * of a stale BIOS silently winning. dc_nvmem.bin and VMU
     * saves are core-created and never touched. Returns true
     * when a real BIOS is staged; false means HLE, never a
     * load gate. No BIOS is bundled or downloaded.
     */
    fun prepareDreamcastBios(): Boolean {
        val system = directoriesManager.getSystemDirectory()
        val destination = File(system, "dc")
        if (!destination.mkdirs() && !destination.isDirectory) return false
        val catalog = SUPPORTED_BIOS.filter { it.systemID == SystemID.DREAMCAST }
        var staged = false
        for (bios in catalog) {
            val source = File(system, bios.libretroFileName)
            val target = File(destination, bios.libretroFileName)
            if (!firmwareMatches(source, bios)) {
                if (target.isFile) target.safeDelete()
                continue
            }
            if (!firmwareMatches(target, bios)) {
                val temporary = File.createTempFile("bios-", ".part", destination)
                try {
                    source.copyTo(temporary, overwrite = true)
                    if (!firmwareMatches(temporary, bios) || !temporary.renameTo(target)) {
                        throw IOException("Cannot stage Dreamcast BIOS")
                    }
                } finally {
                    temporary.delete()
                }
            }
            staged = true
        }
        return staged
    }

    fun getMissingBiosFiles(
        coreConfig: SystemCoreConfig,
        game: Game,
    ): List<String> {
        val regionalBiosFiles = coreConfig.regionalBIOSFiles

        val system = directoriesManager.getSystemDirectory()

        fun installed(name: String): Boolean {
            val file = File(system, name)
            return SUPPORTED_BIOS.filter { it.libretroFileName == name }.any { firmwareMatches(file, it) }
        }

        val regionalCandidates = regionalFirmwareCandidates(game.title, regionalBiosFiles)
        val missingRegional = regionalCandidates.takeUnless { it.any(::installed) }.orEmpty()
        val missing = (coreConfig.requiredBIOSFiles.filterNot(::installed) + missingRegional).distinct()
        // Point at the in-app per-system import (like PS2), never
        // at manually creating folders. Only required-BIOS systems
        // reach here (Lynx, Sega CD); optional/HLE never gates.
        return missing.map { name ->
            val system =
                SUPPORTED_BIOS.firstOrNull { it.libretroFileName == name }?.systemID
                    ?: SystemID.entries.firstOrNull { it.dbname == game.systemId }
            if (system != null && system in SystemFolders.BIOS_REQUIRED_SYSTEMS) {
                "$name — Settings > BIOS and firmware > " +
                    "${SystemFolders.folderName(system)} BIOS > Import"
            } else {
                name
            }
        }
    }

    fun deleteBiosBefore(timestampMs: Long) {
        Timber.i("Pruning old bios files")
        SUPPORTED_BIOS
            .map { File(directoriesManager.getSystemDirectory(), it.libretroFileName) }
            .distinct()
            .filter {
                it.lastModified() < normalizeTimestamp(timestampMs) &&
                    !Ps1Bios.isManual(it) &&
                    !File(it.parentFile, ".${it.name}.imported").isFile
            }
            .forEach {
                Timber.d("Pruning old bios file: ${it.path}")
                it.safeDelete()
            }
    }

    @Deprecated("Use the suspend variant")
    fun getBiosInfo(): BiosInfo {
        ensureBiosFolders()
        val system = directoriesManager.getSystemDirectory()
        val activePs2 = Ps2BiosStore(system).active()
        val detected = mutableListOf<Bios>()
        val missing = mutableListOf<Bios>()
        SUPPORTED_BIOS.groupBy { it.libretroFileName }.values.forEach { variants ->
            val file = File(system, variants.first().libretroFileName)
            val match = activePs2?.takeIf { it in variants } ?: identifyFirmware(file, variants)
            if (match != null) {
                detected.add(match)
            } else {
                missing.add(variants.first())
            }
        }
        return BiosInfo(detected, missing, activePs2)
    }

    suspend fun getBiosInfoAsync(): BiosInfo =
        withContext(Dispatchers.IO) {
            getBiosInfo()
        }

    fun tryAddBiosAfter(
        storageFile: StorageFile,
        timestampMs: Long,
        openStream: () -> InputStream,
    ): Boolean {
        val knownName = storageFile.name.lowercase() in names
        val knownCrc = crcLookup.containsKey(storageFile.crc?.uppercase())
        if (!knownName && !knownCrc) return false
        if (storageFile.size > MAX_FIRMWARE_BYTES) return false
        // In a per-system BIOS folder (bios/lynx/, bios/segacd/,
        // bios/ps2/) only that system's firmware imports, so a file
        // dropped in the wrong folder cannot silently satisfy
        // another system. Outside bios/, legacy anywhere-import
        // by name/CRC is unchanged.
        val folderSystem = SystemFolders.biosSystemForPath(storageFile.path)
        val catalog =
            if (folderSystem != null) {
                SUPPORTED_BIOS.filter { it.systemID == folderSystem }
            } else {
                SUPPORTED_BIOS
            }
        if (catalog.isEmpty()) return false
        return importKnownFirmware(
            directoriesManager.getSystemDirectory(),
            catalog,
            openStream(),
            manual = false,
            timestamp = normalizeTimestamp(timestampMs),
        )
    }

    private fun normalizeTimestamp(timestamp: Long) = (timestamp / 1000) * 1000

    data class BiosInfo(
        val detected: List<Bios>,
        val notDetected: List<Bios>,
        val activePs2: Bios?,
    )

    companion object {
        private val SUPPORTED_BIOS =
            listOf(
                *apexPs2Bios.toTypedArray(),
                Bios(
                    "scph101.bin",
                    "6E3735FF4C7DC899EE98981385F6F3D0",
                    "PS One 4.5 NTSC-U/C",
                    SystemID.PSX,
                    "171BDCEC",
                ),
                Bios(
                    "scph7001.bin",
                    "1E68C231D0896B7EADCAD1D7D8E76129",
                    "PS Original 4.1 NTSC-U/C",
                    SystemID.PSX,
                    "502224B6",
                ),
                Bios(
                    "scph5500.bin",
                    "8DD7D5296A650FAC7319BCE665A6A53C",
                    "PS Original 3.0 NTSC-J",
                    SystemID.PSX,
                    "FF3EEB8C",
                ),
                Bios(
                    "scph5502.bin",
                    "32736F17079D0B2B7024407C39BD3050",
                    "PS Original 3.0 PAL",
                    SystemID.PSX,
                    "D786F0B9",
                ),
                Bios(
                    "psxonpsp660.bin",
                    "C53CA5908936D412331790F4426C6C33",
                    "PS1 BIOS (PSP 6.60)",
                    SystemID.PSX,
                    "5660F34F",
                ),
                Bios(
                    "scph5501.bin",
                    "490F666E1AFB15B7362B406ED1CEA246",
                    "PS Original 3.0 NTSC-U/C",
                    SystemID.PSX,
                    "8D8CB7E4",
                ),
                Bios(
                    "scph1001.bin",
                    "924E392ED05558FFDB115408C263DCCF",
                    "PS Original 2.2 NTSC-U/C",
                    SystemID.PSX,
                    "37157331",
                ),
                Bios(
                    "bios_CD_U.bin",
                    "854B9150240A198070150E4566AE1290",
                    "Sega CD USA (alternate revision)",
                    SystemID.SEGACD,
                ),
                Bios(
                    "gba_bios.bin",
                    "A860E8C0B6D573D191E4EC7DB1B1E4F6",
                    "Game Boy Advance BIOS",
                    SystemID.GBA,
                ),
                Bios(
                    "gb_bios.bin",
                    "32FBBD84168D3482956EB3C5051637F5",
                    "Game Boy boot ROM (mGBA)",
                    SystemID.GB,
                ),
                Bios(
                    "gbc_bios.bin",
                    "DBFCE9DB9DEAA2567F6A84FDE55F9680",
                    "Game Boy Color boot ROM (mGBA)",
                    SystemID.GBC,
                ),
                Bios(
                    "bios_MD.bin",
                    "45E298905A08F9CFB38FD504CD6DBC84",
                    "Mega Drive startup ROM (optional)",
                    SystemID.GENESIS,
                ),
                Bios(
                    "bios_E.sms",
                    "840481177270D5642A14CA71EE72844C",
                    "Master System Europe boot ROM",
                    SystemID.SMS,
                ),
                Bios(
                    "bios_U.sms",
                    "840481177270D5642A14CA71EE72844C",
                    "Master System USA boot ROM",
                    SystemID.SMS,
                ),
                Bios(
                    "bios_J.sms",
                    "24A519C53F67B00640D0048EF7089105",
                    "Master System Japan boot ROM",
                    SystemID.SMS,
                ),
                Bios(
                    "bios.gg",
                    "672E104C3BE3A238301ACEFFC3B23FD6",
                    "Game Gear boot ROM",
                    SystemID.GG,
                ),
                Bios(
                    "lynxboot.img",
                    "FCD403DB69F54290B51035D82F835E7B",
                    "Lynx Boot Image",
                    SystemID.LYNX,
                    "0D973C9D",
                ),
                Bios(
                    "bios_CD_E.bin",
                    "E66FA1DC5820D254611FDCDBA0662372",
                    "Sega CD E",
                    SystemID.SEGACD,
                    "529AC15A",
                ),
                Bios(
                    "bios_CD_J.bin",
                    "278A9397D192149E84E820AC621A8EDD",
                    "Sega CD J",
                    SystemID.SEGACD,
                    "9D2DA8F2",
                ),
                Bios(
                    "bios_CD_U.bin",
                    "2EFD74E3232FF260E371B99F84024F7F",
                    "Sega CD U",
                    SystemID.SEGACD,
                    "C6D10268",
                ),
                Bios(
                    "bios7.bin",
                    "DF692A80A5B1BC90728BC3DFC76CD948",
                    "Nintendo DS ARM7",
                    SystemID.NDS,
                    "1280F0D5",
                ),
                Bios(
                    "bios9.bin",
                    "A392174EB3E572FED6447E956BDE4B25",
                    "Nintendo DS ARM9",
                    SystemID.NDS,
                    "2AB23573",
                ),
                Bios(
                    "dc_boot.bin",
                    "E10C53C2F8B90BAB96EAD2D368858623",
                    "Dreamcast BIOS (optional, HLE built in)",
                    SystemID.DREAMCAST,
                ),
                Bios(
                    "firmware.bin",
                    "E45033D9B0FA6B0DE071292BBA7C9D13",
                    "Nintendo DS Firmware",
                    SystemID.NDS,
                    "945F9DC9",
                    "nds_firmware.bin",
                ),
            )
    }
}
