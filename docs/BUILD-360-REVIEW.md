# ApexRGS Android build 360 licensing review

**Production remains blocked.** The review covers [build 360](https://github.com/xpheremsicariox/ApexRGS/actions/runs/53052875575) from [draft 63](https://github.com/xpheremsicariox/ApexRGS/pull/63). Its test merge was `26193004cc07985bc347c8bf970ac3e1231cfae6` with PR head `5f5762198c581776d397a7aa25e76ae7d1de96a6`. Later notice changes must be checked in a new APK.

| Artifact | SHA-256 |
| --- | --- |
| Test APK | `83abf2eea81cb1754d5473d5fcef646b7c25a50c98e69eb14837ee5b6bc39603` |
| Build provenance ZIP | `08e70ce9c274a7f379a96f3506484ace6603006a12c0b67527ef8ca00dae4cad` |
| Packaged Dolphin Sys ZIP | `2f02cfad4e62e0f72edb7368c806bfecc6dea4cf55db0effd8cdd18ef3e39b62` |

## What the evidence shows

- All 69 core libraries across 19 projects match the build report and earlier reviewed binary hashes. [The inventory](core-provenance.json) pins each Android ABI separately. All 19 reference license files match their upstream Git blobs. Some projects share identical license text.
- 61 libraries across 17 projects contain a matching commit prefix. DOSBox Pure and Beetle Cygne only supplied version strings (1.0-preview3 and v0.9.35.1). A marker cannot establish the complete source, patches or dependencies of a binary.
- The [binary collection](https://github.com/Swordfish90/LemuroidCores/tree/fee2e824525daa22bcf318f96127fe43fa8a15ad) uses mutable Libretro nightlies. Trace Dolphin and Flycast separately through their prepared binary inputs. The app, patched LibretroDroid and libchdr source snapshots match their recorded hashes. They leave the emulator build inputs unresolved. ARMSX2 is downloaded separately and needs separate review if redistributed.
- All 2,666 bundled Dolphin Sys files match the [candidate tree](https://github.com/libretro/dolphin/tree/d53ba41be239378f32b449d3afb28ce0bd1baf8b/Data/Sys) by path and content. This identifies the data independently of the executable.
- All 14 retained cheat indexes reproduced from their source listings. Thirteen use libretro-database under CC BY-SA 4.0. The PS2 index uses 609 filenames for 590 CRCs from two separate collections listed in NOTICE.md. Confirm rights for those listings and on-demand patches. No explicit grant was identified in the reviewed project roots. The draft removes the orphaned Nintendo DS index present in build 360.
- Build 361 expands offline notices from 18 to 32 files, including component references and Apache Commons and XZ notices. Check the remaining Gradle and native dependencies, inherited metadata database, fonts, shaders, icons and artwork against actual distribution terms.

## Terms requiring specific review

Read the pinned texts identified by each inventory entry before distribution. Free downloads alone do not establish compatibility with the GPLv3 frontend.

| Project | Review needed |
| --- | --- |
| Snes9x | Preserve notices and confirm noncommercial use. The JMA exception excludes derivatives. All four binaries contain “This binary was not created with JMA support.” The [candidate Android build](https://github.com/libretro/snes9x/blob/5a40cd5514e63e691e39141d64267798357a1424/libretro/jni/Android.mk) uses a source list omitting JMA. Confirm the actual flags and filter sources. |
| Genesis Plus GX | Review the commercial use and sale prohibition and the complete source requirements for modified distributions, including component sources and applicable exceptions. |
| FinalBurn Neo | Check the restrictions on profit and donation solicitation, publication of changes, verbatim license and inherited MAME terms. |
| MAME 2003-Plus | Check noncommercial distribution, source availability, naming and derivative requirements. |

## Follow-up on build 361

The [build 361](https://github.com/xpheremsicariox/ApexRGS/actions/runs/53059782685) native report covers APK SHA-256 `28c7eef25f12bda4049f4c35c6b95c1a9aeeee2c5e1252f15660ce2cac9475b5`. All 69 core paths and hashes match build 360. Re-running `tools/audit-native.py` on build 360 recovered 69 distinct GNU build IDs and these Android ELF notes. They identify the toolchain reported in each binary. They cannot identify local source edits or all compiler flags.

| NDK version and build | API | Libraries | Projects |
| --- | --- | ---: | --- |
| r21d / 6528147 | 21 | 44 | DOSBox Pure, FCEUmm, Gambatte, Genesis Plus GX, Handy, Beetle NeoPop, Beetle PCE Fast, Beetle Cygne, mGBA, ProSystem, Snes9x |
| r28c / 13676358 | 21 | 23 | FBNeo, MAME 2003-Plus, Mupen64Plus-Next, PCSX ReARMed, PPSSPP, Stella |
| r29 / 14206865 | 21 | 2 | Dolphin, Flycast |

Six candidate source archives were checked against the pinned commits, license blobs and Android build files. These are leads for obtaining or reconstructing the build records. The changes after build 361 add two offline notice files, bringing the total to 34.

- [DOSBox Pure](https://github.com/schellingb/dosbox-pure/blob/d743cfd9342c083ef6d3cecfc08c9af28a1481c8/dosbox_pure_ver.h) now references the preview3 tag. The earlier reference said preview2. Both the license and DOSBOX-AUTHORS are byte-identical across those two revisions.
- [Beetle Cygne](https://github.com/libretro/beetle-wswan-libretro/blob/2aeb47d3a58bf0360c686f842d9bb5bd201306fe/jni/Android.mk) passes the Git version through C++ flags while the version string is constructed in `libretro.c`. This could explain why only the version is visible. Both version-only projects remain unresolved.
- [FBNeo](https://github.com/libretro/FBNeo/blob/56ab07bab7ba385d49e7da3324f68fc597a51e49/src/burner/libretro/Makefile.common) lists the converted Source Han Sans font and µGUI. Include the font and µGUI notices, dr_libs and SNES driver licenses, plus the specific MAME terms referenced by FBNeo. The separate [MAME 2003-Plus build](https://github.com/libretro/mame2003-plus-libretro/blob/870e8ba3fa4e6635e2eb9d85c939589498659c32/jni/Android.mk) has its own MAME 0.78 terms.
- [Genesis Plus GX](https://github.com/libretro/Genesis-Plus-GX/blob/cecccacf767b1c8e86af3e315223b052a7f81b95/libretro/jni/Android.mk) enables CHD and Tremor. Include the notices for libchdr, LZMA, Zstandard, the NTSC filter, minimp3 and Tremor. Check LGPL obligations for the NTSC code, actual linked components and source delivery. The Snes9x review is recorded above.

To reproduce the native records, run `python3 tools/audit-native.py ApexRGS.apk --output native.json` with GNU readelf available. Match by file and SHA-256 before reusing the build IDs. Missing ELF notes leave the corresponding fields absent.

## Build records to obtain

Use the hashes from the inventory for each supplier. Suggested request for the original builders follows.

> For each listed Android library and SHA-256, please provide the exact upstream repository and full commit, all patches and submodule revisions, dependency sources, Android NDK and compiler versions, build scripts, flags and configuration for that ABI, applicable licenses and notices, and a durable link to the corresponding source. Please identify the build log or manifest tying those inputs to that binary.

If those records cannot be obtained, rebuild from pinned sources and retain the full inputs, patches, build commands, output hashes and notices. Review permissions independently. Supply the applicable corresponding source alongside the exact APK and test access as a recipient without maintainer credentials. Keep all five release checks open until supported by evidence.

## Recheck from the repository root

```sh
python3 tools/test-release-review.py
python3 tools/record-provenance.py --check-cores /path/to/build-360.apk
python3 tools/verify-notices.py
python3 tools/verify-notices.py /path/to/new-draft.apk
python3 tools/record-provenance.py --check-release
```

The last command should fail until the outstanding evidence is recorded. A passing binary comparison only confirms the reviewed set has stayed the same.
