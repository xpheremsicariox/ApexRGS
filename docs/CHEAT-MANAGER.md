# Cheat Manager

Open Settings → Cheat Manager or the code icon on the library toolbar. Choose a system and a game. You can also open Cheat codes from a game's menu or from Play during a session. Toggle a named cheat, confirm the warning and tap Save. Cancel or Back discards changes. Back up saves before enabling cheats.

## Catalogs

ApexRGS ships compressed filename lists from the libretro-database cheat catalog. Selecting a game checks the system, normalized title, filename, known region tags and revision tags locally. If a single set matches, ApexRGS requests that file from raw.githubusercontent.com. Multiple matches prompt you to choose a set. GitHub can see the requested catalog name. The app never uploads your disc or local file path. Once saved, the list is available offline. Find online repeats the lookup.

Catalog support covers Dreamcast, PSP, PS1, NES, SNES, Game Boy, Game Boy Color, GBA, Nintendo 64, Nintendo DS, Mega Drive, Sega CD, Master System and Game Gear. Catalog coverage varies by release. Check the region and version before enabling anything. A filename match cannot guarantee correct codes. Incorrect codes can crash a game or damage saves.

New entries start off. Search and star favorites in the list. Options contains the master switch, import, manual editing, Enable shown and Disable all. Catalogs support 1,000 named entries per game, up to 32 enabled and 16,384 active code characters. Unrecognized formats and placeholders are skipped. Rebuild the filename lists using tools/index-cheats.py with the recursive GitHub tree for the revision in CheatBrowser.kt.

## PSP using PPSSPP

Choose PSP, select a game and toggle the named CWCheat entries you want. Tap Save and resume. The first activation can take a second of gameplay. Import .cht is available under Options. Back up saves first. Some codes have a permanent effect even after deactivation.

The app reads the DISC_ID from PARAM.SFO in ISO, CSO v1 or PBP files. Only matching IDs are shown, including when the game file has been renamed. An ID can cover more than one patch revision, so codes can still be incompatible. No ID or no matching file means no automatic list. If the storage provider blocks direct access, try the in-game Play menu after a cached launch.

At launch the PSP cheat engine starts disabled. ApexRGS checks the running game ID before applying the saved switches, then generates the active CWCheat groups in the app's saves/PSP/Cheats/<DISC_ID>.ini. Updates replace the managed file. Keep any personal codes in a separate backup. If a nonempty custom file already occupies that path, ApexRGS leaves it in place and pauses its own cheats.

## Experimental Dreamcast cheats

Select a game, check the region and revision, then tap the matching catalog name. The frontend handles simple RetroArch constant-value entries in the 16 MiB Dreamcast system RAM buffer exposed by Flycast. It supports aligned little-endian 8-, 16- and 32-bit entries. Consecutive entries marked “(Continued)” share one switch. Complex commands, repetitions and placeholders requiring a replacement value are skipped. Coverage varies. Manual entry is unavailable for Dreamcast and bulk enabling is disabled on both Dreamcast and PSP.

Back up your VMU first. Use only the matching release and test one switch at a time. These entries are matched by name and tags, so check the edition carefully. Changes to game memory or saves may persist after deactivation. Gameplay testing on an Android device is pending.
