# ApexRGS 1.19.2 data credits

The [signed Android build](https://github.com/xpheremsicariox/ApexRGS/commit/4a91157c1f40c6c207033a1486880bbd57b69da7) contains game metadata and filename indexes. It uses separate licenses for its frontend, emulator libraries and data.

## Game database

Game metadata by [Libretro database contributors](https://github.com/libretro/libretro-database/tree/d9d504ef71d8205b0d9bda7beed9326537180094), distributed under [Creative Commons Attribution-ShareAlike 4.0 International](https://creativecommons.org/licenses/by-sa/4.0/). The [upstream license](https://github.com/libretro/libretro-database/blob/d9d504ef71d8205b0d9bda7beed9326537180094/LICENSE) is included in ApexRGS as CC-BY-SA-4.0.txt. The same terms apply to this adapted database.

Filippo Scognamiglio and Lemuroid contributors supplied the [SQLite database](https://github.com/Swordfish90/Lemuroid/commit/344db257fe00d1dcd20c960832b1cc274f8df458). The [conversion script](https://github.com/Swordfish90/libretro-sqlite-db/blob/1e4e31d7df469b5254200293c6ae9312e11cc0e1/libretro-sqlite-db.py) selects fields, labels systems, decodes serial numbers, excludes unnamed entries and deduplicates arcade entries by CRC. ApexRGS retains the database unchanged. The linked Libretro revision reproduces all 104,073 ordered records from 24 system datasets. The SQLite file does not identify a unique historical checkout. A metadata entry alone does not indicate gameplay support.

## Cheat indexes

The 13 non-PS2 filename indexes use data by [Libretro database contributors](https://github.com/libretro/libretro-database/tree/75b018f679a938334ef4e3c4981e53ecfa6341fc/cht) under [CC BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0/). ApexRGS filters filenames by system, removes extensions, sorts and compresses the lists. The modified lists retain that license.

The separate PS2 lookup table comes from the [main](https://github.com/xs1l3n7x/pcsx2_cheats_collection/tree/6cb57b55939f47dd91a157bfb6cdc7fd157a780c) and [European](https://github.com/complicatiion/pcsx2_europe_cheats_collection/tree/9886a7a771e38d7ba65cf5826544ddc846d78b55) collections. It contains game serials where available, executable CRCs and region labels. It contains no patch bodies. No license for the separately downloaded PS2 patch content is asserted here.

## Network library

OkHttp includes data from the [Public Suffix List](https://publicsuffix.org/list/public_suffix_list.dat) under the [Mozilla Public License 2.0](https://www.mozilla.org/MPL/2.0/). The original OkHttp public suffix notice and MPL text are in the APK.
