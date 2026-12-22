# Phase 5.6 — distribution compliance checklist (2026-12-22)

## Completed

- Root COPYING verified identical to upstream Lemuroid GPLv3 text (blob
  1a201918d1eb52602e314eb572815cd5a83196fa); keep unchanged.
- Identify original developer, fork maintainer and modifications date.
- Remove upstream store badges and screenshots from README introduction.
- Bundle original GPL, native frontend GPL, existing Play! notice, Dolphin
  licensing overview, four restricted-core reference licenses and inherited
  dependency notices; expose offline in Settings > About.
- Link ApexRGS and original source repositories. Preserve package ID.

## Phase 7 evidence and safeguards (2026-12-22)

- Build #58 passed before Phase 7.
- Inspected the pinned LemuroidCores tree and its update_cores.ipy: the collection
  contains precompiled libraries and an updater using mutable Libretro nightlies;
  it does not provide a complete per-binary source/build manifest.
- Added core-provenance.json for all 22 emulator core IDs. Source links and
  license categories are reference leads, not claims of verified binary origin.
  melonDS variant remains unconfirmed. Play! has a recorded revision and hash
  but is still partial; Dolphin and its separately downloaded Sys remain unpinned.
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
- Add the exact pinned Play! and Oboe license texts. The historical Play! notice
  is retained as a historical record, not represented as the pinned source text.
- Known non-commercial core references: Genesis Plus GX, Snes9x, FinalBurn Neo,
  MAME 2003-Plus. Review compatibility/permissions even for free distribution.

## Release blockers

1. Archive each distributed APK's exact app source revision, build scripts,
   patch manifest and complete corresponding source for GPL-covered binaries,
   including required submodules and build inputs. Make corresponding source
   accessible to recipients under GPLv3 section 6. A generic upstream link or
   mutable nightly is insufficient.
2. Match each legacy core binary to exact source and license revision. The
   pinned LemuroidCores binary collection is not itself corresponding source.
   Match Dolphin's nightly to its actual source and include all applicable
   per-file and Sys asset notices. Review Play! transitive dependencies too.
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
