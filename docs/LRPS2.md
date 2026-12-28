# ParaLLEl PS2 on Android

ParaLLEl PS2 (LRPS2) is the default PS2 engine on this experimental branch. It runs in the ApexRGS game process on ARM64 Android. No separate emulator installation is needed.

## First launch

1. Open **Settings → BIOS and firmware → Import BIOS or firmware files**. Select a supported 4 MiB BIOS dump from your PS2. If you already imported one, check the selected version. No console firmware comes with the app.
2. Put the disc in a folder named `PS2` or `PlayStation 2` inside the games folder. Keep PS1 and PSP folders separate. Keep single-disc `.7z` archives intact on local storage. Extract ZIP archives first.
3. Rescan and launch the game from **PlayStation 2 (experimental)**. The startup message identifies ParaLLEl PS2 and shows the region and serial when recognized. If a game is missing, check **Last scan report**.
4. Use the DualShock 2 layout. The core manages its own memory cards. Save states and fast-forward are disabled. Software rendering is the initial setting and can be slow. Try **Auto (OpenGL ES 3.1)** in PS2 renderer settings and restart the game to test hardware rendering.

Choose **ApexPS2 (homebrew)** in Core selection for the [Star Catch demo](APEXPS2.md). Switch back to **ParaLLEl PS2** for retail discs.

## Disc formats

| File | Handling |
| --- | --- |
| ISO | Full ISO 9660 image with 2048-byte sectors. Start here for compatibility testing. |
| CSO, CISO | CSO v1. ApexRGS caches CISO with a CSO extension for LRPS2. |
| ZSO | LZ4 compressed disc with a ZISO header. |
| CHD | Standalone disc with readable DVD or CD data sectors. Parent-dependent sets are excluded. |
| CUE | A single binary data track starting at 00:00:00. Keep the referenced BIN beside it. Supported modes are MODE1/2048, MODE2/2352 and MODE2/2336. Convert multi-track sets to CHD first. |
| 7z | One ISO, CSO, CISO, ZSO, CHD or single-track CUE with its data file in the same archive folder. Use an unencrypted archive with up to 10 GiB of unpacked contents. |

Leave enough free storage for the unpacked disc. ApexRGS reads the beginning of an archived ISO during scanning and extracts the disc into the game cache on launch. Other formats and ISOs with boot files deeper in the disc may need extraction during scanning. If an archive fails to open, extract it manually and rescan the disc.

ApexRGS checks SYSTEM.CNF and the BOOT2 executable before launch, then gives LRPS2 the full disc or data track. A successful scan does not guarantee game compatibility. Android document providers and CISO aliases can require free cache space equal to the entire image. Source files remain unchanged.

## Build and validation

Run `python3 tools/prepare-lrps2.py` before Gradle alongside the other native preparation scripts. The script validates the Android core hash and symbols and prepares pinned libchdr sources for the scanner. To reuse saved build inputs, pass `--core-zip PATH --chdr-archive PATH`. If the nightly changes, review the new version and hash before updating the pin. See [core provenance](core-provenance.json).

The selected BIOS is checked and staged at `system/lrps2/pcsx2/bios/selected.bin`. LRPS2 receives its own system root. It uses the built-in game database. The initial software renderer avoids requiring a hardware context. Auto requests the frontend's preferred graphics API.

For device testing, start with an ISO, check both sticks, audio and a scene change, save to a memory card, close the game and reload. Compare the same scene in both renderer modes. Record the device, disc serial and last game diagnostic if startup fails.
