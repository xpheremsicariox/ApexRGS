# Phase 5.7 — Cheat manager

Open the in-game pause menu, choose Cheat codes, add a name and paste codes.
Toggle individual entries and the master switch, save and resume. Edits/removals
are staged until Save. Existing flat cheat lists migrate on first save; old
enabled state is preserved. Codes remain per game URI and system. No online
cheat database is downloaded. No game files are modified by the manager.

Supported formats: existing NES, SNES, GB/GBC and GBA, plus PS1 GameShark/
Action Replay and Genesis/Mega Drive Game Genie and full-width Action Replay.
PS1 multi-line groups are submitted together to PCSX ReARMed. Other cores
retain per-line submission. Input syntax is checked, not the actual effect
or compatibility with a game revision. New cheats start disabled. The total
32-line / 1024-character limit is retained to bound native input.

Source references: libretro/pcsx_rearmed frontend/libretro.c retro_cheat_set
and libretro/Genesis-Plus-GX libretro/libretro.c decode_cheat/retro_cheat_set
(51348f65738b0c75f4b8b4488fbc67645e3769af). Actual bundled-core behavior
requires device testing; the exact older binary/source matching is outstanding.
Play! at fcca0c4ad8dc6cbc4f182194a067247a9c564f7c has an empty cheat
implementation, so PS2 is not exposed. PSP and GameCube remain unsupported
by this manager pending core-specific investigation.

Build #56 passed before this phase. Test migration, adding/editing/removing,
disabled/master state, conditional PS1 codes, per-game separation, resume,
restart and save safety. Core reset removes active cheat definitions but
cannot necessarily undo prior memory writes. Use backups.
