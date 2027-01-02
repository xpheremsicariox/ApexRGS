# Optional PlayStation 2 engine

ApexRGS loads ARMSX2 inside its game process on ARM64 Android. The APK includes the disc scanner and controls. The engine is a separate install. PS1 and PSP need no changes.

## Setup

1. Open **Settings** on mobile. Tap **ARMSX2** just below **Rescan**, then **Install PS2 engine**. Wait for **Installed and verified**. The app downloads about 13 MB from Libretro and installs a 34 MB library in private storage.
2. Open **Settings → Add ROMs → System BIOS** and tap **Import BIOS files**. Choose a supported 4 MiB dump from your PS2 console. Under **Supported**, expand **PlayStation 2** to select a default BIOS. Region matching defaults to on. Turn it off to force the selected BIOS. No firmware comes with the engine.
3. Put one uncompressed ISO in a folder named `PS2` or `PlayStation 2` under your games directory and rescan. Choose the game under **PlayStation 2 (experimental)**. Keep PS1 and PSP in separate folders.
4. Start with OpenGL ES. If a game has graphics problems, switch the PS2 renderer to Software and restart the game. Both modes require a working graphics context. Software can be slow.
5. Check the first playable scene, both sticks and L3/R3. Make a memory card save, close the game and reopen it to verify the save. Use **Play** in the pause menu for manual save slots, quick saves and fast-forward. Speed depends on the phone and game.

## Per-game performance

Open **Performance** to adjust **Clock Speed (CPU)** for a game. Start at 100%. A lower setting can reduce CPU load but may cause timing problems. Use **Use global** to return to the shared PS2 setting.

**Automatic Performance Tuning** checks game speed and tries one setting at a time. Some adjustments take effect on the next launch. Under **Display**, choose OpenGL or Software. A saved Vulkan preference still falls back to OpenGL in this build.

## Cutscene timing

ARMSX2 starts at 59.94 Hz and can announce a new video rate after boot or during a game. ApexRGS schedules PS2 frames from elapsed time, including PAL 50 Hz and progressive modes. It preserves the 48 kHz audio stream and catches up at most one missed game tick per draw at normal speed. Sustained CPU or graphics overload can still cause slowdown.

**Display → PS2 graphics · This game → Adaptive display resolution** is on by default. Four consecutive seconds below 90% speed temporarily cap display output at 480p. The app tries the original size again after 30 seconds near full speed and waits longer between repeated attempts. Heat protection still takes priority. Quality and manual 2× or higher settings skip this adjustment. It works with the FPS overlay hidden and leaves internal resolution, touch controls and game settings alone.

After a PS2 audio underrun, the app waits for about one extra frame of sound before restarting playback (half a frame in low latency mode). Resetting the audio queue restores the usual buffer target.

For a device check, keep the same installed engine and normal speed. Enable **Game → On-screen → FPS / speed OSD**, then close the menu. Dashes appear until the first one-second sample. The display stays visible at zero during a stall.

- **FPS** counts pictures submitted by ARMSX2. Requests to show the previous picture again do not count.
- **Speed** compares completed emulation calls with the requested game rate. A 30 FPS cutscene can run at 100% speed. When the rate changes, the percentage briefly shows a dash while a new sample is collected.
- If the picture freezes while speed stays near 100%, check whether the engine is submitting pictures. A low percentage means the frontend is completing fewer calls than requested. These readings alone cannot identify the cause of audio glitches.

Replay the same scene through the return to gameplay. Check dialogue, lip sync and the speed percentage. If speed drops, keep **Game size** unchanged and try **Display → PS2 graphics · This game → Low-end** with **OpenGL ES**. Save in-game, close and reopen the game. Low-end uses 1× internal resolution and caps output at 540p. Game size only changes the area used to draw the picture. Record the game, region and installed engine revision for comparisons.

After preparing LibretroDroid, run `bash tools/test-ps2-timing.sh` for the host timing tests. They require a C++17 compiler and no game files.

## Updates and credits

**Settings → ARMSX2** shows the verified engine revision or a short SHA-256 identifier for a newer signed build. Tap **Check and install update**. ApexRGS checks Libretro’s signature first and skips the ZIP if you already have that engine. No background downloads run. Save to a memory card before updating because save states can depend on the engine version.

If Libretro publishes its ZIP and signature at different times, verification may fail temporarily. Keep your current engine and retry later. **Import ARMSX2 ZIP or .so** accepts the offline builds listed below, including older backups.

[ARMSX2](https://github.com/ARMSX2/ARMSX2) is developed by the ARMSX2 team and contributors, based on [PCSX2](https://github.com/PCSX2/pcsx2). [Libretro](https://buildbot.libretro.com/) provides the separate Android core build.

**Remove engine and keep saves** removes the downloaded library. It leaves the BIOS, game files and ARMSX2 memory cards in place. Clearing Android app data or uninstalling ApexRGS can remove private saves.

## Memory cards and save states

Save from inside the game to use ARMSX2 memory cards. Long-press any PS2 game in the library and choose **PS2 memory cards** to back up cards or import a card into an empty slot. To restore a backup, import it before playing for the first time. While playing, save in the game and use **Pause → Play → PS2 memory cards → Quit and manage cards**. Transfers wait for the game to close. The two standard slots use Mcd001.ps2 and Mcd002.ps2. Import accepts raw 8, 16, 32 or 64 MiB PS2 card images with spare page data. The game decides which slots it uses. Keep an external backup before updating the engine.

Manual save states use the current engine format. Keep a normal memory card save as well. Quick saves last for the current session. ApexRGS leaves automatic restore off for PS2. Load a state with the same game, disc order and active disc.

## Cheats and compatibility

Open **Settings → Cheat Manager → PS2**, select the game and choose a disc if prompted. **Cheat codes** in the library or Play menu opens the same list. If the game needs to be unpacked or uses a playlist, launch it once first. ApexRGS looks up the boot executable CRC in its [catalog index](CHEAT-MANAGER.md#ps2). Coverage varies by revision. You can also merge a matching PNACH under **Options**.

Back up your saves, select individual switches and tap **Save**. Close and reopen the game to apply changes, including turning cheats off. **Compatibility and patches** holds widescreen and deinterlacing settings and the compatibility rating for your device.

## Disc swapping

Put a UTF-8 M3U playlist beside 2–8 ISO, CSO, ZSO or CHD images in the PS2 folder. List one filename per line in disc order. Use plain filenames without paths. For example, a two-disc playlist can contain these lines.

```text
Adventure (Disc 1).iso
Adventure (Disc 2).iso
```

Rescan, launch the **playlist** and use **Play → Swap disc** when prompted. Individual discs remain available separately. The BIOS follows the first disc at launch. Allow space for all images when Android needs to copy them.

## Performance and graphics

Open **Pause → Performance** or **Pause → Display**. The PS2 graphics card shows the renderer and internal scale used at launch. Settings on this card apply to the current game. Save in-game, close it and reopen it to apply changes. The **Battery saver · All systems** switch affects every console.

| Preset | Internal resolution with Auto selected | Display output limit |
| --- | --- | --- |
| Auto | Follows PS2 settings, with Low-end as the fallback on low-RAM devices | Follows profile |
| Battery saver | 1× | 480p |
| Low-end | 1× | 540p |
| Balanced | 1× | 720p |
| Quality | 2× on OpenGL ES | Device resolution |

Start with **Balanced**, **OpenGL ES** and **1×**. Try 2× when play is smooth. Higher scales up to 4× increase GPU load. For missing textures or broken effects, try **Software**. It runs at 1× and lets you choose up to four workers, subject to available CPU cores. Battery saver and Low-end limit it to one worker.

On high-refresh displays ApexRGS requests a compatible 60 Hz mode at the current resolution. This leaves emulation speed unchanged. At launch, Android power saving or moderate heat activates the battery limits without overwriting saved choices. During play, Android 10 and later can temporarily lower display output to 480p as the phone heats up. Output returns to the session limit once the phone cools. The internal resolution stays fixed until the next launch.

## DualShock 2 touch controls

In landscape, both sticks sit inward from the D-pad and face buttons. In portrait, L3 and R3 sit between the sticks, above SELECT and START. Hold the separate L3 or R3 button to keep it pressed while moving a stick. You can also tap the center of a fixed stick for a quick click.

Open the pause menu and choose **Edit Controls** to move, resize or hide individual controls, including the two-button shortcut. Saved offsets still apply to the new layout.

## Discs

The scanner checks SYSTEM.CNF, its BOOT2 path and the target executable. Check **Last scan report** for rejected images. A recognized disc can still fail to boot.

- Use ISO with 2048-byte sectors, CSO/CISO v1, ZSO or a standalone CHD. ApexRGS checks the contents of `.ciso` files. It can also open a plain PS2 ISO or ZSO with this extension. If the scan report identifies a GameCube CISO, move it to the GameCube folder and rescan. Changing a filename cannot convert a game to a different console.
- For CUE, keep the matching single binary data track beside the sheet. Accepted modes are MODE1/2048, MODE1/2352, MODE2/2352 and MODE2/2336 starting at 00:00:00.
- Put each unencrypted `.7z` in a dedicated PS2 folder such as `PS2`, `PS2 Games` or `Sony - PlayStation 2`, then rescan. Each archive can contain one supported disc with up to 10 GiB of unpacked contents. Keep CUE and track in the same directory. Leave enough free storage for the unpacked disc. Some images require extraction during scanning. If the Android file provider only streams data, ApexRGS also needs temporary space for the archive.
- Use M3U for the supported multi-disc formats listed above.
- Use local, seekable storage. Extract ZIP files containing games first. The engine ZIP picker is only for the Libretro engine package.

## Build and verification

Run `python3 tools/prepare-chd.py` before Gradle for the read-only libchdr scanner. The APK build does not fetch ARMSX2. The GitHub Actions branch build checks that the APK contains no PS2 engine.

The installer verifies the [Libretro signature](https://buildbot.libretro.com/nightly/android/latest/arm64-v8a/armsx2_libretro_android.so.sig) for the [ARM64 nightly](https://buildbot.libretro.com/nightly/android/latest/arm64-v8a/armsx2_libretro_android.so.zip) using Android’s SHA256withECDSA provider and the [Libretro production public key](https://github.com/libretro/RetroArch/blob/3590dfa7152e1fd2366d3ddd5afacb36f5e3c7a1/core_signing_keys.h) with ID `d28989b6af403a92`. The signed RACSIG01 record binds the exact core filename, build timestamp and SHA-256 of the extracted bytes. New downloads must be ARM64 ELF shared libraries up to 64 MiB, signed at or after the d248e5ad build. ApexRGS keeps the previous engine if verification fails. A signing key change requires review and an app update.

The loader checks the file again offline. For builds outside the table, it checks the stored signature and binary digest together. The following exact size and SHA-256 pairs also support existing installations and manual imports without a network connection.

| Revision identified in the library | Bytes | SHA-256 of uncompressed library |
| --- | ---: | --- |
| [643ee069](https://github.com/ARMSX2/ARMSX2/tree/643ee0696f80129df3e91bccddd76a2a1e63ba53) | 34247000 | `d2e69515fcac40a754863e872d4c8f123e9986b6c6d1a80e1a1c4c559cfd1cea` |
| [d883613a](https://github.com/ARMSX2/ARMSX2/tree/d883613a29b07ed7d2d47535c59c2df2d85020d7) | 34257624 | `ff396be78da8eeeabb01b87dc94f69b9066045c24ca3c130797a46970f034d64` |
| [dc50d418](https://github.com/ARMSX2/ARMSX2/tree/dc50d4188a51e98b9f91198678533809284be13f) | 34279576 | `6524e94f202aef8039c07647b26518a67df2af3fa44423f57af1df2e6b17fb00` |
| [d248e5ad](https://github.com/ARMSX2/ARMSX2/tree/d248e5ad759c77ecec2621345ce8d079578f5d50) | 34278872 | `9474f2db834dee030c18606536d118a51e9adc5d99a18c84350027fb42fc5c7e` |

For a release check, download the ZIP and its matching signature from the links above. Test a fresh signed installation outside the embedded list, a second check without a ZIP download, offline launch verification, and rejection of a modified file. To test manual import separately, set `APEXRGS_PS2_ZIP` to a ZIP listed in the table.

```sh
APEXRGS_SIGNED_PS2_ZIP="$PWD/armsx2_libretro_android.so.zip" APEXRGS_PS2_SIG="$PWD/armsx2_libretro_android.so.sig" ./gradlew :apex-shared:testDebugUnitTest --rerun-tasks --tests '*Ps2EngineTest'
```

The ZIP must contain only `armsx2_libretro_android.so`. Engine data lives in `system/armsx2/pcsx2/` under app storage, with the selected BIOS at `bios/selected.bin`.

See the [upstream libretro interface](https://github.com/ARMSX2/ARMSX2/blob/643ee0696f80129df3e91bccddd76a2a1e63ba53/pcsx2-libretro/Main.cpp) for the graphics and BIOS options. The revision string alone does not establish a reproducible build. Review source and license obligations before distributing any engine binaries.
