# ApexRGS for Android

Play your own retro games on Android phones, tablets and Android TV. ApexRGS is a free, independently maintained fork of [Lemuroid](https://github.com/Swordfish90/Lemuroid), created by Filippo Scognamiglio (Swordfish90) and contributors. Pherem Sicario maintains ApexRGS.

## Install ApexRGS 1.19.2

**[Download the signed 1.19.2 APK](https://github.com/xpheremsicariox/ApexRGS/releases/download/v1.19.2/ApexRGS-1.19.2-PR65.apk)** · Android 6 or later · [Latest release and sources](https://github.com/xpheremsicariox/ApexRGS/releases/latest)

1. Open **ApexRGS-1.19.2-PR65.apk** (182 MB) from Downloads. Choose **Install** or **Update**. You only need the APK to play.
2. Choose an existing games folder and tap **Rescan**, or use **Settings → Add ROMs → Game ROMs** to import games by system.
3. Add any required firmware under **System BIOS**. For PS2 on ARM64 devices, install [ARMSX2](docs/PS2.md) in Settings.

Supply your own games and BIOS files. [Installation and save transfers](docs/INSTALL.txt) · [What's new](docs/RELEASE-NOTES.md) · [Sources and licenses](docs/LICENSE-COMPLIANCE.md)

## Moving from an older installation

ApexRGS now installs alongside Lemuroid and earlier ApexRGS builds that used its Android ID. **Keep the old app installed until you verify your saves.** Private data stays with each installation. See the [transfer steps](docs/INSTALL.txt).

On mobile, open **Settings → About ApexRGS** to check the Android package ID. Release builds use `com.pheremsicario.apexrgs` and test builds use `com.pheremsicario.apexrgs.debug`.

## Open-source license and credits

The modified Lemuroid frontend is distributed under [GNU GPL version 3](COPYING). Individual cores and libraries have separate licenses. See [NOTICE.md](NOTICE.md), [bundled notices](apex-app/src/main/assets/licenses/) and the [distribution notes](docs/LICENSE-COMPLIANCE.md).

ApexRGS is intended for free distribution on GitHub. A free public Patreon post can link to the same release and source downloads. Keep access independent of paid membership, commercial promotion and fundraising. Some bundled cores restrict commercial use, and FinalBurn Neo prohibits requests for donations to support projects using it.

### Supported Systems:
- Atari 2600 (A26) ([stella](https://docs.libretro.com/library/stella/))
- Atari 7800 (A78) ([prosystem](https://docs.libretro.com/library/prosystem/))
- Atari Lynx (Lynx) ([handy](https://docs.libretro.com/library/handy/))
- Nintendo (NES) ([fceumm](https://docs.libretro.com/library/fceumm/))
- Super Nintendo (SNES) ([snes9x](https://docs.libretro.com/library/snes9x/))
- Game Boy (GB) ([gambatte](https://docs.libretro.com/library/gambatte/))
- Game Boy Color (GBC) ([gambatte](https://docs.libretro.com/library/gambatte/))
- Game Boy Advance (GBA) ([mgba](https://docs.libretro.com/library/mgba/))
- Sega Genesis (aka Megadrive) ([genesis_plus_gx](https://docs.libretro.com/library/genesis_plus_gx/))
- Sega CD (aka Mega CD) ([genesis_plus_gx](https://docs.libretro.com/library/genesis_plus_gx/))
- Sega Master System (SMS) ([genesis_plus_gx](https://docs.libretro.com/library/genesis_plus_gx/))
- Sega Game Gear (GG) ([genesis_plus_gx](https://docs.libretro.com/library/genesis_plus_gx/))
- Nintendo GameCube on ARM64 ([Dolphin](https://github.com/libretro/dolphin))
- Dreamcast on ARM64 ([Flycast](https://github.com/flyinghead/flycast))
- Nintendo 64 (N64) ([mupen64plus](https://docs.libretro.com/library/mupen64plus/))
- PlayStation 1 (PSX) ([PCSX-ReARMed](https://docs.libretro.com/library/pcsx_rearmed/))
- PlayStation 2 ([optional ARMSX2 engine](docs/PS2.md) on ARM64)
- PlayStation Portable (PSP) ([ppsspp](https://docs.libretro.com/library/ppsspp/))
- DOS ([DOSBox Pure](https://github.com/schellingb/dosbox-pure))
- Arcade ([MAME 2003-Plus](https://github.com/libretro/mame2003-plus-libretro))
- FinalBurn Neo (Arcade) ([fbneo](https://github.com/libretro/FBNeo/))
- NEC PC Engine (PCE) ([beetle_pce_fast](https://docs.libretro.com/library/beetle_pce_fast/))
- Neo Geo Pocket (NGP) ([mednafen_ngp](https://docs.libretro.com/library/beetle_neopop/))
- Neo Geo Pocket Color (NGC) ([mednafen_ngp](https://docs.libretro.com/library/beetle_neopop/))
- WonderSwan (WS) ([beetle_cygne](https://docs.libretro.com/library/beetle_cygne/))
- WonderSwan Color (WSC) ([beetle_cygne](https://docs.libretro.com/library/beetle_cygne/))

## Features

- Scan folders and import individual games, ZIP or 7z files.
- Play with a gamepad or customize the size, position and layout of touch controls.
- Use fast-forward, local multiplayer and save states where supported.
- Back up saves, imported games, BIOS files, memory cards and control layouts.

### Customize the mobile interface

- On **Home**, tap **Customize** to change the accent, use compact covers, or move and hide
  sections. Changes save immediately. **Restore defaults** resets the Home layout and accent.
- The featured card opens the last game you played, including favorites. Tap its three dots
  for game actions. Tap a console to browse its games or the refresh icon to rescan.
- In the built-in emulator menu, tap **Edit** beside **Quick actions**. Select up to three
  shortcuts in the order you want them, then tap **Done**. Clear a selection to make room.
  Each console remembers its own choices. Other available actions stay in the list.
- Restart and Quit ask for confirmation.

### Saving battery on a phone

Turn on **Settings → General → Battery saver** or use **Performance → Battery saver**
in the game menu. Close and reopen the game for the change to take effect.
The switch is off by default and applies across consoles.

Battery saver requests 60 Hz on compatible high-refresh displays and limits the
game surface to 960 × 540 or the portrait equivalent. It keeps the controls full
size and skips HD filters and immersive backgrounds. The picture may look softer.
Dreamcast defaults to 640 × 480 with anisotropic filtering off. Explicit core
settings still take priority. Your speed, audio and saved graphics choices stay
intact. Turn Battery saver off and reopen the game to restore the usual graphics.

### Playing on older devices

On phones and Android TV, open **Settings → General → Performance mode** and start a game.
This limits the game surface to 1280 × 720 pixels (or the portrait equivalent), preserves
the aspect ratio, and uses the Smooth filter without HD upscaling or immersive backgrounds.
Controls stay full size. Turn the switch off and reopen the game to restore your display settings.

With Performance mode off, the Auto filter uses Smooth on devices Android identifies as
low RAM and on OpenGL ES 2 devices. You can still select a specific filter or enable HD mode.

### Vibration

Enable **Rumble** for games and cores that support it. **Device rumble** uses the
phone when no enabled gamepad is connected. Controllers with fixed vibration
strength respond to strong signals from either motor channel.

### Per-game performance

Open **Performance preset** in the game menu. Pick a profile, tap **Save for this game**, then close and reopen the game. **Auto** uses a recommendation for this device. Manual settings can override a preset.

PS2 has its own [graphics, clock speed and automatic tuning controls](docs/PS2.md).

On TV, choose a console under **Settings → Performance by console**.
Options you set in the in-game core menu take priority over preset defaults.

| Preset | Display | Core defaults |
| --- | --- | --- |
| Speed | Up to 960 × 540, Smooth filter, HD and immersive backgrounds off | Lighter graphics settings where supported |
| Balanced | Up to 1280 × 720 with the same display effects off | Unchanged |
| Quality | Full display size with your saved effects | Higher internal resolution or fewer skipped frames where supported |

- **Nintendo 64** uses 320 × 240 without hybrid filtering in Speed and 640 × 480 in Quality.
- **PSP** uses 480 × 272 without anisotropic filtering or frame duplication in Speed.
  Speed also lets the core skip up to one frame when it falls behind. If you
  set either frame-skip option in the game menu, your settings take priority
  over that automatic preset. Quality uses 960 × 544.

Speed can make images softer or motion less smooth. The smaller surface reduces the
work of drawing the final image. CPU-heavy games can still run slowly. If audio crackles,
try turning off **Prefer low-latency audio** in **Advanced settings**. For quiet games,
enable **Boost quiet game audio** there and reopen the game. This raises quiet sounds
and limits peaks while leaving the Android media volume unchanged.

### Adjusting gameplay timing

Open **Settings → Advanced settings** and reopen the game after making changes.
All three switches are off by default.

- **Prefer 60 Hz during play** asks Android for 60 Hz or 59.94 Hz at the current
  resolution. Try it if motion looks uneven on a high-refresh screen. Android
  can ignore the request. The game keeps its original emulation speed.
- **Immediate touch input** on phones asks Android to deliver touch movement
  without waiting for the next display frame. Turn it off if the extra CPU work
  makes gameplay less smooth.
- **Mute during fast-forward** silences accelerated playback. When you return
  to normal speed, the game uses your latest in-game sound setting.

In the in-game **Display** menu, choose **In-game menu colors** to switch between
Navy, Apex red, Forest and Violet. The controller skin is set separately.

### Customizing controls

- **Touch layout** — Hold the on-screen menu button, then choose **Edit Controls**.
  Select **Left**, **Right** or **Both** to adjust the size and margins of each control
  group. Some layouts also support rotation. Turn off **Allow D-pad diagonals** for
  four-way movement. **More** opens **Show all** and **Panel**. On narrow screens,
  it also contains **Snap to grid** and **Reset layout**.
- **Reset layout** — Confirm to restore both sides to their original positions,
  sizes and visibility for this game and orientation. Combos, button style, skin
  and stick settings stay in place. To move just one button back, tap it and
  choose **Reset position**.
- **Group** — In Edit Controls, drag a box around the centers of the controls you
  want together, or tap to add and remove individual controls. Drag inside the
  box to move them. **Snap** aligns the group center to the grid. Use **−** and
  **+** to resize the controls and their spacing together. **Clear** drops the
  selection and keeps your changes.
- **Swap** — Tap two controls to exchange positions. Each keeps its label,
  size and action. Tap the first control again to cancel that selection.
- **Quick actions** — On phones, turn on **Settings → Input → Show quick actions**.
  The top bar keeps the menu accessible with a controller connected. Supported games
  also show fast-forward, Quick Save and Quick Load. Quick Load becomes available
  after a successful Quick Save and asks before replacing your progress. Quick saves
  expire when you close the game.
- **Controller mapping** — On phones and Android TV, open **Settings → External devices**
  and select a console under **Edit button mapping for**. Only changed buttons override
  the shared mapping. Assigning a button frees its previous key. **Use shared mapping**
  clears the selected console’s overrides for that device. Choose **All consoles** to
  edit shared bindings and two-button shortcuts. Gameplay shortcuts use player one.
  Button mapping applies to digital controls. Analog axes keep their existing behavior.

### Keeping your progress

- Save inside the game when possible. For games that use `.srm` files, the app keeps one
  local backup in `save-backups`, separate from cloud sync. The first save creates the backup.
  After that, it holds the previous distinct save. If the main file is missing or empty,
  the app restores the backup on launch and shows a message.
- Use a numbered save slot for a snapshot you want to load after restarting the app.
  Quick Save lasts for the current game session. State support varies by emulator core.
- If saving on exit fails, retry after checking storage or cancel to keep playing.
  Quitting without saving may lose recent progress.

The backup is stored with the app and can be lost if you clear app data or uninstall.
It cannot detect errors inside a nonempty save. It does not cover save states, numbered
slots or other file formats.

If the app cannot read an automatic save, it stops before starting a new session.
To skip that state, open the game’s library menu and choose **Restart**. You can
still use any in-game save. The next automatic save may replace the skipped state.

Automatic saves use faster compression and may take up more storage. Numbered
slots keep the standard compression setting.

### Game tools

- On mobile, long-press a game to export or import its raw in-game save. Save in the
  game and quit first, then wait for sync to finish. Imports require an existing
  `.srm` of the same size (up to 16 MiB). Use the same game and version, since size
  alone cannot establish compatibility. Export a copy before replacing your save.
  The next launch skips older automatic states. Numbered slots stay unchanged.
- For NES, SNES, Game Boy, Game Boy Color and Game Boy Advance, open **Cheat codes**
  from the mobile game menu or long-press the game in the library. Enter one code per
  line, enable the list and save. Support depends on the core and game version.
  Disable codes from the library if a game stops starting.
- On mobile or TV, choose **Game image size** in Settings and reopen the game.
  The default is 100%. Smaller sizes keep the original proportions and leave room
  around the image. Use **Viewport alignment** to position it vertically.

### PlayStation setup

Select a single ROMs directory in ApexRGS. Create the following subfolders in it
and tap **Rescan**. Folder names are case insensitive. Start with uncompressed games for the first scan.
ISO files can belong to several consoles, so the folder decides which one to use.

| Folder | Game files | Opens in |
| --- | --- | --- |
| `PS1` or `PSX` | CUE with BIN tracks, CHD, PBP, ISO, M3U | Built-in PCSX ReARMed |
| `PSP` | ISO, CSO, PBP | Built-in PPSSPP |
| `PS2` or `PlayStation 2` | ISO, CSO, CISO, ZSO, CHD, single data track CUE/BIN, one disc per 7z, M3U disc sets | [Install ARMSX2 in Settings](docs/PS2.md) |

- **PS1** works with the built-in BIOS replacement. For a console BIOS, open
  **Settings → Add ROMs → System BIOS → Import BIOS files** on mobile and select a
  supported 512 KiB dump. The file is identified by its contents and survives
  library rescans. Supported versions are listed on that screen.
- **PSP** uses built-in firmware support.
- **PS2** uses the optional in-app ARMSX2 engine. Tap **ARMSX2** under **Rescan** in Settings to install it. Long-press a PS2 game in the library and choose **PS2 memory cards** to import or back up cards. Import and select your PS2 BIOS and set region matching in **Settings → Add ROMs → System BIOS**.

### Per-system folders and BIOS

ApexRGS scans the folder you select, including existing XGames folders,
without creating, renaming or deleting files or folders there. Rescan to
play games already in that folder. Existing folders from earlier versions
are left in place. System folder names are case insensitive.

Open **Settings → Add ROMs → Game ROMs**. Choose **Nintendo**, **PlayStation**
or **Other**, then tap a system such as **N64** and pick your files. ApexRGS
copies the files into its own system folder and rescans. Keep the originals
because uninstalling the app removes imported copies.

Select individual game files, ZIP or 7z archives. On Android 7 or later you
can also drag files from a file manager onto the system button. Only games
supported by that system can be imported. Arcade ZIP sets stay packed.
For other systems, use archives containing the game files directly.
Keep each CUE with all its tracks. Archives unpack into the selected system
folder, so filenames must be unique. A single-track ISO 9660 `.raw` file
imports as an ISO for 2048-byte sectors or as a CUE/BIN pair for 2352-byte
Mode 1 or Mode 2 data tracks on PS1 and PS2.

When files already exist in the destination, **Replace** installs the selection.
**Keep existing** cancels the entire import. The external folder remains read-only.

Use **Settings → Add ROMs → System BIOS → Import BIOS files** to select files for multiple consoles at once.
Choose loose BIOS files, ZIP or 7z archives, or drop them onto the import button on Android 7 or later.
ApexRGS checks the contents against the supported catalog. BIOS archives allow up to 256 entries and 128 MiB expanded. Under **Supported**, required systems appear first in amber.
Tap a system to see installed files, remove a BIOS or check available versions. Expand PlayStation 2 to set its default.
Imported firmware stays in app storage.
ApexRGS can also read existing BIOS folders during a scan.

| ROMs folder | BIOS folder | BIOS file | Why |
| --- | --- | --- | --- |
| `lynx/` | `bios/lynx/` | `lynxboot.img` | Handy cannot boot Lynx games without the boot ROM |
| `segacd/` | `bios/segacd/` | `bios_CD_U.bin` / `bios_CD_E.bin` / `bios_CD_J.bin` | Genesis Plus GX needs the matching-region Sega CD BIOS |
| `ps2/` | `bios/ps2/` | your PS2 BIOS | ARMSX2 setup, see PlayStation setup above |

If a required BIOS is missing, the game does not launch and ApexRGS
points to the system's Import button in Settings instead of exiting. Systems with
built-in HLE or optional BIOS (PS1, Game Boy family, Master System,
Game Gear, Genesis, Dreamcast) need no BIOS folder.
PSP and Dreamcast use built-in support.
ROM and BIOS files are always your own; none are bundled or
downloaded.

Compatibility and performance depend on the device and game.
[Core versions, sources and licenses](docs/core-provenance.json)

### Opening games from storage

The first launch after updating may need to extract a ZIP or copy game files again.
Keep enough free space for the uncompressed game. Later launches can reuse those
files while they fit within **Cache size limit**. Directly loaded games skip this copy.

The cache uses each source location, size and modification time to detect changes.
If your storage provider omits timestamps and a same-size replacement still opens
the old game, close the game and clear the app’s cache in Android settings.

### Rescanning your library

If a scan stops, reconnect your storage or select the ROM folder again to restore
read access, then use **Rescan**. Games found before an interruption may already
appear. The app waits for a complete folder listing before removing missing games
and their custom artwork. Selecting a different, empty folder can still remove
those library entries after a successful scan.

For multi-disc games, keep the playlist, cue sheets and tracks in the same folder.
Use the exact filenames in the playlist, one per line in disc order.

### Library artwork

For recognized games, the app requests cover images over HTTPS from the
[Libretro thumbnail repositories](https://github.com/libretro-thumbnails/libretro-thumbnails)
on GitHub. These requests include the console and game title. Existing library links
update when displayed, without a rescan. If the cover is missing, the app tries a
title screen. Availability varies by game and region.

On mobile, long-press a game and choose **Add custom artwork** or **Replace custom
artwork**. The app saves a local PNG up to 768 pixels per side. Replacing an image
keeps the previous one until the new copy is ready. **Remove custom artwork** restores
automatic artwork.

## Building ApexRGS from source

See [Android builds and signing](docs/RELEASE-PACK.md) for the full procedure. GitHub Actions produces test builds and signing inputs. Install the signed APK from Releases for regular use.

For [1.19.2](https://github.com/xpheremsicariox/ApexRGS/releases/tag/v1.19.2), use the sources-and-notices ZIP for the app, modified frontend, CHD reader and credits. The separate core archive contains reference sources for 19 emulator projects. Exact correspondence to the original emulator builds remains unverified.

Run `python3 tools/prepare-libretrodroid.py` before Gradle or Android Studio sync.
The script fetches the pinned LibretroDroid 0.14.0 source and its submodules, then
applies the native EGL shared-context backport from upstream commit
`45e716fcc632f66161797f0954fa33e056738ed6` while retaining the 0.14.0 Android view API.
The generated checkout is ignored by Git; Android SDK platforms 33 and 35, build tools 34.0.0,
CMake 3.22.1 and NDK 26.1.10909125 are used by CI.
See [LibretroDroid source and GPL license](https://github.com/Swordfish90/LibretroDroid).

### Nintendo GameCube (experimental)

ApexRGS integrates the ARM64 Dolphin libretro core and its Sys files. CI runs
`python3 tools/prepare-chd.py` and `python3 tools/prepare-dolphin.py` before Gradle. Run both scripts for local builds.
On a cache miss, the build reads three files from the signed 1.19.2 APK. It checks the APK hash, the Dolphin and Flycast ARM64 libraries, and the Dolphin Sys archive. It never runs the downloaded app.
For offline builds, set `APEX_BUILD_APK` to the signed 1.19.2 APK. Existing local copies of builds 318 and 308 are still accepted through `APEX_BUILD_318_APK` and `APEX_BUILD_308_ZIP`.
Source: https://github.com/libretro/dolphin (GPL-2.0-or-later).

Place your GameCube discs in a folder named `GameCube` or `gc`, and rescan.
ISO/GCM and RVZ images are detected from their disc headers, even outside a
GameCube folder. TGC is detected from its container magic; GCZ and CISO require
a recognized GameCube folder. A ZIP whose first file is a recognized GameCube
disc is indexed and extracted on launch. Extract 7z/RAR archives before scanning.
Wii is not enabled. System files are installed
from the packaged Sys archive on first launch; memory cards remain in Dolphin's
own save directory. Optional user-dumped regional IPL files may be placed in
`saves/dolphin-emu/User/GC/USA/IPL.bin`, or the EUR/JAP
region directory. No copyrighted IPL is bundled. Most games do not require an IPL.
GameCube controls include a C-stick, Z, full L/R and separate half-press L/R.
Open **Play → Fast-forward** to select 2×, 3×, 4× or 8×. Actual speed depends on the game and device.
Use **Play → Cheat codes** for built-in Action Replay and Gecko switches matched to the disc revision.
Use in-game saves on Dolphin memory cards. GameCube save states are disabled.
