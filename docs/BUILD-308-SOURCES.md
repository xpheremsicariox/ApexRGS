# Android build 308 source investigation

Commit `e7b6075381b732276965945c5ebfd0d7cee21dc4` · [CI run](https://github.com/xpheremsicariox/ApexRGS/actions/runs/52574726127)

APK SHA-256 `b38f5ab8c9dc7a6daddbfa7b05cb84a09c921213d195cc5ba674f0fd909422dc`

All 78 packaged core libraries matched the binaries used during the build. The counts below show how many ABI variants contained the same revision string. The links resolve those strings to source candidates. A revision string cannot establish local patches, dependencies or build flags. No core has been cleared on this evidence alone.

| Core | Matched variants | Source candidate |
| --- | ---: | --- |
| citra | 0/1 | Unresolved |
| desmume | 4/4 | [`7f05a8d4`](https://github.com/libretro/desmume/commit/7f05a8d447b00acd9e0798aee97b4f72eb505ef9) |
| dolphin | 1/1 | [`d53ba41be239378f32b449d3afb28ce0bd1baf8b`](https://github.com/libretro/dolphin/commit/d53ba41be239378f32b449d3afb28ce0bd1baf8b) |
| dosbox_pure | 0/4 | Unresolved |
| fbneo | 4/4 | [`56ab07bab`](https://github.com/libretro/FBNeo/commit/56ab07bab7ba385d49e7da3324f68fc597a51e49) |
| fceumm | 4/4 | [`5cd4a43`](https://github.com/libretro/libretro-fceumm/commit/5cd4a43e16a7f3cd35628d481c347a0a98cfdfa2) |
| flycast | 0/1 | Unresolved |
| gambatte | 4/4 | [`b752252`](https://github.com/libretro/gambatte-libretro/commit/b75225203ffea8b65124bb31acb598e91e7f22d9) |
| genesis_plus_gx | 4/4 | [`cecccacf`](https://github.com/libretro/Genesis-Plus-GX/commit/cecccacf767b1c8e86af3e315223b052a7f81b95) |
| handy | 4/4 | [`fca2392`](https://github.com/libretro/libretro-handy/commit/fca239207e9c111da3e85d2faf0b1b9d7524e498) |
| mame2003_plus | 4/4 | [`870e8ba3`](https://github.com/libretro/mame2003-plus-libretro/commit/870e8ba3fa4e6635e2eb9d85c939589498659c32) |
| mednafen_ngp | 4/4 | [`139fe34`](https://github.com/libretro/beetle-ngp-libretro/commit/139fe34c8dfc5585d6ee1793a7902bca79d544de) |
| mednafen_pce_fast | 4/4 | [`d5c2b28`](https://github.com/libretro/beetle-pce-fast-libretro/commit/d5c2b28ee6931ae43a4a79455937693ae8ccc8a1) |
| mednafen_wswan | 0/4 | Unresolved |
| melonds | 0/4 | Unresolved |
| mgba | 4/4 | [`c758314a6`](https://github.com/mgba-emu/mgba/commit/c758314a639aa0066e7b65a8341448181b73c804) |
| mupen64plus_next_gles3 | 4/4 | [`222acbd`](https://github.com/libretro/mupen64plus-libretro-nx/commit/222acbd3f98391458a047874d0372fe78e14fe94) |
| pcsx_rearmed | 4/4 | [`228c14e1`](https://github.com/libretro/pcsx_rearmed/commit/228c14e10e9a8fae0ead8adf30daad2cdd8655b9) |
| ppsspp | 3/3 | [`eab2cc85bc`](https://github.com/hrydgard/ppsspp/commit/eab2cc85bca530d47873c2015457cfa754a0115d) |
| prosystem | 4/4 | [`acae250`](https://github.com/libretro/prosystem-libretro/commit/acae250da8d98b8b9707cd499e2a0bf6d8500652) |
| snes9x | 4/4 | [`5a40cd55`](https://github.com/libretro/snes9x/commit/5a40cd5514e63e691e39141d64267798357a1424) |
| stella | 4/4 | [`749a21f65`](https://github.com/stella-emu/stella/commit/749a21f653cf85fcedf4fe514ac8df1ad308be8e) |

## Source archive checksums

- ApexRGS-app-source.tar.gz — `a05ca52f83fc18a17b98d384238469cdc54fd8d0a2bc2c529e7dcaaf9e895b1f`
- LibretroDroid-patched-source.tar.gz — `2743d24c681f01d702a4e12db0ea6d82ebbf651af5dc132408e6f03282e5615b`
- libchdr source tarball — `e4978b4701cba7e429789c8db51af32c8b0032f85f51c140def49556eafd867d`

The CI source archives cover the frontend only. The separate libchdr tarball is pinned by tools/prepare-chd.py. Preserve the archives before the CI retention period ends.
