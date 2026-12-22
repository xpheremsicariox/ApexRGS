# ApexRGS emulator modernization and PS2 recovery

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

## Phase 2: PS2 boot and video diagnostics

- Phase 1 build #47 completed successfully. No PS2 device boot confirmation yet.
- Match the Play! core's actual CRT output dimensions rather than permanently
  assuming 640x448. Resize on the frontend before the next core frame.
- Sample nine pixels on the shared color attachment after producer completion,
  at most once per 120 callbacks after the first sample. Stop probing once a
  nonblack sample is observed. This is a sparse diagnostic, not proof that an
  entire frame is black or that the title is playable.
- Report video callback count, audio sample-frame count and pixel status after
  20 seconds without visible output. Pixel status: 0 not sampled, 1 all sampled
  pixels dark, 2 nonblack sample, -1 readback failed. These are cumulative
  counters, not FPS. Preserve the status in Android process-state summary.
- Precreate the existing Play! data directory and directory-based memory cards
  under app files; no migration, deletion or reset of existing saved data.
- The core binary and Java VM bridge are unchanged. No new BIOS requirement.
- Device acceptance: boot a verified compatible ISO, observe the actual title,
  save in-game, exit and reload. A successful build alone is insufficient.

## Phase 3: native lifecycle and graphics ownership

- Phase 2 build #48 passed; PS2 device boot remains unverified.
- Track initialized, loaded and hardware-context stages to avoid invalid unload calls.
- Fail EGL switches explicitly instead of drawing in the wrong context. Bind the
  shared core context offscreen for shutdown when the driver supports it.
- Rebuild the software renderer on context recreation; hardware context loss
  exits through the error path instead of reusing stale GL objects.
- Use unique ownership of renderer objects and delete replaced shader programs.
  Remaining GL resources are reclaimed by EGL context destruction.
- Dispatch direct touch input to the GL thread. Queued calls propagate exceptions
  and time out after five seconds rather than waiting forever; a running native
  operation cannot be forcibly interrupted. Cleanup is attempted even after errors.
- Regression required: exit, failed load, background/resume, rotation, screen lock,
  software cores, Dolphin, Play! and in-game save persistence. Full hardware
  context recovery and shutdown on drivers rejecting offscreen EGL remain unverified.

## Phase 4: frame scheduling and audio efficiency

- Phase 3 build #49 passed; native device regression remains outstanding.
- Bound non-vsync catch-up to two emulated ticks, dropping excess scheduler debt.
  Reject invalid timing values, and reduce the display/core rate match tolerance
  to 0.5 Hz to avoid treating mismatched refresh rates as identical.
- Dolphin clock-based catch-up uses nominal audio timing rather than the old
  display-rate correction. Other matched-rate cores retain that correction.
- Bound the audio PI integral to avoid slow recovery after sustained underruns;
  bypass interpolation for equal input/output frame counts.
- Send repeatable frame notifications directly via the existing shared flow
  instead of allocating a coroutine per frame. Busy subscribers can miss a
  notification and receive a later one; surface creation events are unchanged.
- Include PS2 in per-system and per-game performance selection. Speed uses 1x
  and disables forced bilinear filtering; quality does not raise PS2 resolution.
  Explicit supported core options still take precedence.
- Benchmark actual emulation speed, sustained temperature, frame timing, audio
  and memory use on device. These changes reduce avoidable overhead but do not
  establish a particular speed increase or solve hardware performance limits.

## Phase 5: dependencies and native compatibility

- Phase 4 build #50 passed. The bundled core submodule is pinned at
  fee2e824525daa22bcf318f96127fe43fa8a15ad; the frontend is pinned separately.
  Keep these tested inputs instead of replacing every core with mutable nightlies.
- Build #50 Dolphin binary SHA-256 was
  3a6b49762f841f73453d3d9bc1a9131ece29361502412abf02bb380013d3643f.
  Debug downloads remain mutable. Release builds can set APEX_DOLPHIN_SHA256
  to reject an unexpected binary. Record the actual APK library and asset hashes
  in each build's native-compatibility report.
- Report all packaged ELF load-segment alignments and dependencies, including
  16 KiB readiness. Report-only for alignment until the legacy core set is
  rebuilt. It is not certification on a 16 KiB device. Android reference:
  https://developer.android.com/guide/practices/page-sizes
- Downloaded cores are staged, checked for the running process ABI and ELF type,
  and installed atomically. Prior core directories are retained.
- Reject Vulkan hardware-render requests: ApexRGS has a GLES/EGL frontend,
  not the libretro Vulkan negotiation and presentation interfaces.
- New PS2 alternatives are real Android ARM64 libretro candidates as of
  2026-12-22: https://docs.libretro.com/library/pcee2/ and
  https://docs.libretro.com/library/armsx2/. Both are listed in the official
  Android ARM64 nightly directory. PCEE2 upstream d12ff5bd3e214909924ea3356815a7b24c5428b4
  disables OpenGL on Android in the inspected core options source. It needs
  Vulkan integration for hardware rendering, or separate software-path testing.
  ARMSX2 documents a GLES 3.2 option and requires matching resources.
  Both require user-provided PS2 BIOS in system/pcsx2/bios, unlike Play!.
  LRPS2 is not a native ARM option according to its libretro documentation.
- tools/audit-native.py --probe-ps2 downloads candidate libraries to temporary
  storage for ELF/exports/dependency checks only; they are not bundled or exposed
  in the game menu. Run before developing the corresponding graphics and BIOS
  integration. No gameplay claims are made from a binary inspection.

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

## Phase 6: stability and settings guidance

- Phase 5.7 build #57 passed before this update.
- Add plain-language descriptions to every currently exposed core option on
  mobile and TV. Explain resolution, JIT, frame skipping, GPU sync, shaders,
  filtering and tradeoffs; distinguish OpenGL ES from unsupported Vulkan.
- Keep selected values visible alongside explanations. Skip empty core option
  lists and tolerate stale indices without crashing or overwriting preferences.
- Check the running process ABI, not all device ABIs, for restricted cores.
  Prefer the ABI-specific download path and validate legacy ELF headers.
- Verify required license assets are in the APK and rename the artifact to
  ApexRGS-debug.apk. This does not establish full licensing compliance.
- Device test matrix: library scan/relaunch; NES/SNES/GB/GBA/Genesis; PS1/PSP;
  N64/DS/3DS; GameCube; PS2 known-compatible disc boot; save/reload; pause,
  background/resume, rotation, screen lock, external controllers and cheats.
  Benchmark game speed, audio, memory and heat before changing more defaults.
- Device results and corresponding-source audit remain outstanding; no
  public release readiness or successful PS2 gameplay is claimed.

## Verification

This is an initial source audit and targeted code change, not confirmation
that PS2 games now render. Build and on-device regression testing are required.
