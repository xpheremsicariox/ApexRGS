# ApexRGS emulator modernization

## Audit scope

Initial review covers the game-loading path, core registry, options, ROM cache,
native core loading, shared
EGL rendering, framebuffer allocation, audio FIFO and resampling, frame
scheduling and diagnostics. It is not yet an exhaustive review of all app
modules and native emulator implementations. Preserve working cores and avoid
unrelated dependency upgrades until regression tests are available.

## Findings and first changes

- Native loader validates ABI API version and closes failed handles.
- Clear stale core options/controller descriptors on deinitialization.
- Release old intermediate shader framebuffers on resize. Allocate before
  discarding the previous framebuffer. Apply dirty resize before core rendering.
- Bound the native audio scratch buffer, guard zero-input resampling, initialize
  underflow samples, and use the actual callback duration for audio PI control.

## Phase 3: native lifecycle and graphics ownership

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
  software cores, Dolphin and in-game save persistence. Full hardware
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
## Next work, in priority order

1. Audit EGL context recreation, core teardown and native thread ownership.
2. Benchmark runtime FPS, input latency, audio underruns, peak memory, cache space
   and sustained thermal performance across cores. Do not confuse display FPS
   with emulation speed or assume all titles reach full speed.
3. Review core version pinning and packaging (Dolphin currently uses a mutable
   nightly), Android GPU backend negotiation and modern Libretro options/timing
   APIs. Consider an upstream LibretroDroid upgrade only after comparing the
   existing patches and running baseline regression tests.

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
  N64/DS/3DS; GameCube; save/reload; pause,
  background/resume, rotation, screen lock, external controllers and cheats.
  Benchmark game speed, audio, memory and heat before changing more defaults.
