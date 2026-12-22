# Apexroid emulator modernization and PS2 recovery

## Audit scope

Initial review covers the game-loading path, core registry, options, ROM cache,
PS2 boot formats, upstream Play! implementation, native core loading, shared
EGL rendering, framebuffer allocation, audio FIFO and resampling, frame
scheduling and diagnostics. It is not yet an exhaustive review of all app
modules and native emulator implementations. Preserve working cores and avoid
unrelated dependency upgrades until regression tests are available.

## Findings and first changes

- Play! source pin fcca0c4ad8dc6cbc4f182194a067247a9c564f7c is also the
  inspected upstream master. A newer binary is not established as a fix.
- Play! advertises ELF, ISO, CSO, ISZ, CUE and CHD. Its boot path does not
  recognize a standalone BIN, yet returns success even when no path was selected.
  Validate uncompressed ISO/BIN through ISO9660 SYSTEM.CNF BOOT2, and use an
  app-private ISO symlink for validated standalone BIN; no ROM conversion or
  modification. Compressed formats still rely on Play! validation.
- Play! uses its own emulated BIOS and memory cards. Imported BIOS dumps do not
  alter its boot behavior. Keep memory card data and existing library.
- The first Play! video callback may be initialization rather than gameplay.
  Require multiple callbacks for the startup diagnostic; log initial dimensions.
- Native loader validates ABI API version and closes failed handles.
- Clear stale core options/controller descriptors on deinitialization.
- Release old intermediate shader framebuffers on resize. Allocate before
  discarding the previous framebuffer. Apply dirty resize before core rendering.
- Bound the native audio scratch buffer, guard zero-input resampling, initialize
  underflow samples, and use the actual callback duration for audio PI control.

## Next work, in priority order

1. Test a verified PS2 ISO at native resolution and a validated BIN. Capture
   native boot/GS logs if the display is still black; check the Play! title's
   compatibility and whether the VM reaches its first real frame. Test cold
   launch, pause/resume, reset, exit and memory-card persistence.
2. Audit EGL context recreation, core teardown and native thread ownership.
   Current Play! uses an external shared GL context and a PS2VM thread; changing
   ownership requires regression testing against Dolphin and other hardware cores.
3. Benchmark runtime FPS, input latency, audio underruns, peak memory, cache space
   and sustained thermal performance across cores. Do not confuse display FPS
   with emulation speed or assume all titles reach full speed.
4. Review core version pinning and packaging (Dolphin currently uses a mutable
   nightly), Android GPU backend negotiation and modern Libretro options/timing
   APIs. Consider an upstream LibretroDroid upgrade only after comparing the
   existing patches and running baseline regression tests.
5. Evaluate maintained PS2 alternatives only if Android ARM64 libretro ABI,
   graphics backend, licensing and real game boot are verified. Standalone
   emulator APKs are not drop-in libretro cores.

## Verification

This is an initial source audit and targeted code change, not confirmation
that PS2 games now render. Build and on-device regression testing are required.
