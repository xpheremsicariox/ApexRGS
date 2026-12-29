# Android build 308 source investigation

Commit `e7b6075381b732276965945c5ebfd0d7cee21dc4` · [CI run](https://github.com/xpheremsicariox/ApexRGS/actions/runs/52574726127)

APK SHA-256 `b38f5ab8c9dc7a6daddbfa7b05cb84a09c921213d195cc5ba674f0fd909422dc`

All 78 packaged core libraries matched the binaries used during the build. The counts below show how many ABI variants contained the same revision string. The merged [signing and notice build](https://github.com/xpheremsicariox/ApexRGS/actions/runs/52589069868) contains the same 78 core hashes. The links resolve those strings to source candidates. A revision string cannot establish local patches, dependencies or build flags. No core has been cleared on this evidence alone.

| Core | Matched variants | Source candidate |
| --- | ---: | --- |
| citra | 0/1 | Unresolved |
| desmume | 4/4 | [`7f05a8d4`](https://github.com/libretro/desmume/commit/7f05a8d447b00acd9e0798aee97b4f72eb505ef9) |
| dolphin | 1/1 | [`d53ba41be239378f32b449d3afb28ce0bd1baf8b`](https://github.com/libretro/dolphin/commit/d53ba41be239378f32b449d3afb28ce0bd1baf8b) |
| dosbox_pure | 0/4 | Unresolved |
| fbneo | 4/4 | [`56ab07bab`](https://github.com/libretro/FBNeo/commit/56ab07bab7ba385d49e7da3324f68fc597a51e49) |
| fceumm | 4/4 | [`5cd4a43`](https://github.com/libretro/libretro-fceumm/commit/5cd4a43e16a7f3cd35628d481c347a0a98cfdfa2) |
| flycast | 1/1 | [`fca27f0`](https://github.com/flyinghead/flycast/commit/fca27f0acddac84e997ecf4bfb2e6e12a8df8ecc) |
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

## Review findings

The [release assets](https://github.com/xpheremsicariox/ApexRGS/releases/tag/v1.19.0) include the [frontend source ZIP](https://github.com/xpheremsicariox/ApexRGS/releases/download/v1.19.0/ApexRGS-1.19.0-frontend-sources.zip), [libchdr source](https://github.com/xpheremsicariox/ApexRGS/releases/download/v1.19.0/libchdr-72db1971.tar.gz) and supplemental notices. The frontend archive matches the CI artifact SHA-256 `538c6c1674c6fdf52a1e82a550d1682ed811c76cf29b97822aa22d098827b987`. The core collection provides binaries only.

All 22 projects have pinned license references in [the inventory](core-provenance.json). The root Mupen64Plus-Next LICENSE contains GPLv2 text. Additional component terms still need review. The PPSSPP file includes a PSPSDK notice for binary distributions. Handy includes K. Wilkins’ notice, and Stella includes an Aaron Giles notice. These and the mGBA MPL 2.0 text are available in the updated About screen.

[Build 312](https://github.com/xpheremsicariox/ApexRGS/actions/runs/52604549549) on merged commit `8ac7a2240c68f00067b3ef45fb380d881ba2c2ed` retained all 78 core hashes from build 308 and packaged 18 notice files. Its build report records SHA-256 `f9f3eb1d29ce4aa3c701dc8ceb3971c2343dac6a5c10f07869a91f5646d0a4aa` for the development APK. Its app, patched frontend and libchdr source archives matched their recorded checksums.

### Four cores without an identified commit

The [collection update](https://github.com/Swordfish90/LemuroidCores/commit/1194b7dcc6208f8dd62b55b66753fde7838dbc91) has an author date of September 22, 2025 and a committer date of November 18, 2025. Neither date establishes when the binaries were built. License links for these cores are comparison references only.

- Citra contains multiple hashes. No unique project revision was established.
- DOSBox Pure reports `1.0-preview3` across all four ABIs. The [September source](https://github.com/schellingb/dosbox-pure/blob/78a2d8b7d1354ca60e3f0e39dae18be7c902ece9/dosbox_pure_ver.h) reports preview2. The [preview3 tag commit](https://github.com/schellingb/dosbox-pure/commit/d743cfd9342c083ef6d3cecfc08c9af28a1481c8) is dated October 8, between the two collection dates. It remains a possible match. The version string alone cannot establish which commit was built.
- Beetle Cygne contains `v0.9.35.1` on all four ABIs. The same version appears in [upstream code](https://github.com/libretro/beetle-wswan-libretro/blob/2aeb47d3a58bf0360c686f842d9bb5bd201306fe/libretro.c) without uniquely identifying the build.
- melonDS DS contains `1.2.0` and `1.3.1` on all four ABIs. Version strings can belong to dependencies.

### Production requirements

For each ABI, obtain the builder's source tree, patches, dependency revisions and build commands or rebuild from reviewed inputs. Confirm the resulting hashes and offer the complete sources alongside the APK. Review the noncommercial conditions for Genesis Plus GX, Snes9x, FinalBurn Neo and MAME 2003-Plus separately from the GPL frontend. Check the remaining bundled data and dependencies listed in [the distribution checklist](LICENSE-COMPLIANCE.md).

## Source archive checksums

- ApexRGS-app-source.tar.gz — `a05ca52f83fc18a17b98d384238469cdc54fd8d0a2bc2c529e7dcaaf9e895b1f`
- LibretroDroid-patched-source.tar.gz — `2743d24c681f01d702a4e12db0ea6d82ebbf651af5dc132408e6f03282e5615b`
- libchdr source tarball — `e4978b4701cba7e429789c8db51af32c8b0032f85f51c140def49556eafd867d`

The separate libchdr tarball is pinned by tools/prepare-chd.py. The GitHub release copies remain available after the CI artifacts expire.
