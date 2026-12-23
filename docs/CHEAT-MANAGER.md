# Cheat Browser

Open the in-game pause menu, choose Cheat codes. **Find online** matches the
game by indexed title / file name (the game entity has no hash or serial) and
fetches that game's `.cht` file on demand from the official
libretro-database repository (`cht/` tree, CC BY-SA 4.0, attribution shown in
the browser and NOTICE.md). Nothing from the database is bundled; fetched
lists are saved per game on device after tapping Save, so they work offline
afterwards. **Import .cht** loads a catalog file from storage as the offline
fallback, and manual add/edit (paste) remains available. Search, favorites,
enable-shown (capped at 32 active cheats) and disable-all are in the browser.
New catalog cheats start disabled; enabling the first cheat asks for
confirmation because cheats can corrupt saves — make a save state first.
Edits are staged until Save. No game files are modified.

Supported systems (core cheat API + catalog format verified against
libretro-database examples): NES (FCEUmm), SNES (Snes9x), GB/GBC (Gambatte),
GBA (mGBA), Genesis/Mega Drive and Sega CD (Genesis Plus GX), Master System
and Game Gear (Genesis Plus GX, Action Replay `00C3-181F` / Game Genie
`XXX-XXX-XXX`), PS1 (PCSX ReARMed), Nintendo 64 (Mupen64Plus-Next GameShark),
Nintendo DS (DeSmuME/melonDS Action Replay). Catalog codes are normalized
from plus/semicolon-joined tokens; placeholder codes containing `?` are
skipped. Catalogs hold up to 1000 entries per game; at most 32 cheats can be
active at once. PSP, PS2 (Play! cheat implementation is empty), GameCube and
3DS remain unsupported — no fake toggles.

Input syntax is checked, not the actual effect or compatibility with a game
revision/region. A wrong-region set may do nothing or crash the game. Core
reset removes active cheat definitions but cannot necessarily undo prior
memory writes. Use backups.

Device testing still required: online match hit rate with real ROM names,
per-core in-game effect for the newly added systems (SMS/GG/Sega CD/N64/DS),
and long catalog scrolling on phone.
