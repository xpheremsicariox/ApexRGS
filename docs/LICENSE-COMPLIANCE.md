# ApexRGS distribution compliance

See the [build 366 review](BUILD-366-REVIEW.md) for the latest binary and source checks. The [build 360 review](BUILD-360-REVIEW.md) covers licensing terms and outstanding requests. Older build notes below are historical.

## Completed

- Root COPYING verified identical to upstream Lemuroid GPLv3 text (blob
  1a201918d1eb52602e314eb572815cd5a83196fa); keep unchanged.
- Identify original developer, fork maintainer and modifications date.
- Remove upstream store badges and screenshots from README introduction.
- Bundle original GPL, native frontend GPL, Dolphin
  licensing overview, four restricted-core reference licenses and inherited
  dependency notices; expose offline in Settings > About.
- Link ApexRGS and original source repositories. Retain upstream attribution under the independent ApexRGS package ID.

## ApexRGS 1.19.2 files

[Release assets](https://github.com/xpheremsicariox/ApexRGS/releases/tag/v1.19.2) include a signed Android APK, app source and notices, emulator source candidates and SHA-256 checksums. The app archive includes LibretroDroid, libchdr, Android notices, data credits and the native binary inventory. The 19 emulator source projects are references. Their historical build inputs remain unverified. See [the signed build and source check](https://github.com/xpheremsicariox/ApexRGS/actions/runs/53325216690).

## Phase 7 evidence and safeguards (2026-12-22)

- Build #58 passed before Phase 7.
- Inspected the pinned LemuroidCores tree and its update_cores.ipy: the collection
  contains precompiled libraries and an updater using mutable Libretro nightlies;
  it does not provide a complete per-binary source/build manifest.
- Added core-provenance.json for the emulator core IDs. Source links and
  license categories are reference leads, not claims of verified binary origin.
  Build 308 contains melonDS DS identification strings. See the current audit below.
- The build records exact APK/native hashes, matching legacy binary hashes,
  submodule revisions, native patch hash, app and patched frontend source
  snapshots, and resolved Gradle runtime dependency tree. These snapshots are
  explicitly incomplete corresponding source; they do not cover all cores.
- Replace the inherited tag-triggered publishing workflow with manual compliance
  preflight. It fails while any inventory item or release check is unresolved.
  Passing the inventory alone is not legal certification; no publishing job exists.
- Preserve all emulator features and existing test APK workflow. Because the
  repository is public, Actions downloads may be public too; avoid distributing
  or promoting test binaries pending review. Debug/test labeling is not an
  exemption from license duties.
- Include the pinned Oboe license text.
- Known non-commercial core references: Genesis Plus GX, Snes9x, FinalBurn Neo,
  MAME 2003-Plus. Review compatibility/permissions even for free distribution.

## Build 308 follow-up

- [Core source investigation](BUILD-308-SOURCES.md) records the exact release commit, archive hashes and candidate commits for 18 of the 22 cores. Four remain unresolved. The source verification flags stay open until the build inputs and licenses have been confirmed.
- The build verifies SHA-256 locks for the Dolphin binary and input Sys archive, checks every bundled license against the source tree, and includes libchdr in the archived sources.
- PS2 filename data comes from separate repositories. Review those permissions independently from the libretro-database terms.
- The private signing key lives outside source control. The public certificate fingerprint is in config/apexrgs-release.sha256.

## Release blockers

1. Archive each distributed APK's exact app source revision, build scripts,
   patch manifest and complete corresponding source for GPL-covered binaries,
   including required submodules and build inputs. Make corresponding source
   accessible to recipients under GPLv3 section 6. A generic upstream link or
   mutable nightly is insufficient.
2. Match each legacy core binary to exact source and license revision. The
   pinned LemuroidCores binary collection is not itself corresponding source.
   Confirm Dolphin's build inputs at the candidate commit and include applicable
   per-file and Sys asset notices.
3. Audit current Gradle/native dependencies, metadata database, shaders,
   fonts, icons and artwork. Historical library notices are not exhaustive.
   Include required Apache NOTICE files and applicable source obligations.
4. Review distribution compatibility of GPL and independently licensed cores.
   Obtain applicable permissions or replace/exclude restricted components before
   commercial distribution. Free distribution alone does not resolve every
   licensing compatibility question. A donation label does not establish permission.
5. Keep unauthorized ROMs, BIOS and game artwork out of distribution. Review
   remaining upstream store metadata, TV banner and assets.
6. Confirm APK notice contents, exact-source availability and attribution
   links at release time. Do not impose additional restrictions on GPL rights.

Maintainer release policy: development/test builds only pending resolution
of these blockers. This is an engineering checklist, not a legal determination.
References: https://www.gnu.org/licenses/gpl-3.0.html and
https://docs.libretro.com/development/licenses/ ; see NOTICE.md for source URLs.
