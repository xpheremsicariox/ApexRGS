# ApexPS2 homebrew preview

ApexPS2 is an original, source-built emulator core inside ApexRGS. The first goal is to run small PS2 Emotion Engine programs that draw directly through the Graphics Synthesizer. The Android app supplies the library, controls and video through its existing LibretroDroid frontend.

For full PS2 disc images, see [ParaLLEl PS2](LRPS2.md). The instructions below apply to the separate ApexPS2 homebrew core.

## Try Star Catch

1. Create a folder called `PS2` or `PlayStation 2` directly inside your selected games folder.
2. Save [StarCatch.iso](../examples/ps2/StarCatch.iso) in that folder. On GitHub use **Download raw file**. Keep it uncompressed. You can keep [StarCatch.elf](../examples/ps2/StarCatch.elf) alongside it.
3. Refresh your library. In Core selection, choose **ApexPS2 (homebrew)** for **PlayStation 2 (experimental)**.
4. Launch **STAR CATCH ISO**. Look for **PS2 ISO · BOOT2 ELF (19328 bytes)** at startup. The standalone **StarCatch** entry launches the ELF directly and skips this message.
5. Move the paddle with the **left stick** or **D-pad**. Star Catch only uses horizontal movement. The right stick and L3/R3 have no action in this game. Catch falling stars to light the ten bars across the top. A miss clears the streak. Use **Restart** to start over.

The demo needs no BIOS. It runs its game logic as guest instructions and uses the experimental ApexPS2 digital input call. It is intended for this core. The first build has no sound, memory cards, save states or fast-forward.

## Optional PS2 BIOS

In **Settings → BIOS**, choose **Import BIOS or firmware files**. Select one or more supported 4 MiB dumps from your own consoles. ApexRGS checks each file by checksum and counts each version once. The first PS2 import becomes active. Later imports keep your choice, including a BIOS imported with an earlier build.

Select a version under **PS2 BIOS** for the next launch. Delete individual copies in the detected list. Removing the active version selects another valid installed copy if available. Removing the last one returns to running without a BIOS.

Programs still start at their ELF entry point. The core makes the ROM available read-only at `0x1FC00000`, `0x9FC00000` and `0xBFC00000`. Importing firmware does not start the BIOS, initialize kernel services or enable commercial games.

## Compatibility boundary

- Use standalone `.elf` files or plain ISO 9660 `.iso` images with 2048-byte sectors. Keep the PS2 folder separate from PS1 and PSP. Files outside an exact PS2 folder or nested inside another PlayStation system are excluded from ApexPS2.
- Store ISOs locally where Android can seek to a specific byte. If a disc does not appear, check **Last scan report** for the reason. A cloud provider that only streams files may require downloading the ISO first.
- The scanner looks for `SYSTEM.CNF` at the root and follows one `BOOT2` path to a 32-bit little-endian R5900 ELF. The library uses the disc label when available and falls back to the filename. Startup shows the serial and inferred region when the executable name supplies them.
- Each ISO launch rechecks the disc, then copies only the boot executable to the app cache. The original image stays unchanged. The core cannot read additional game data from the disc yet.
- A matching executable header identifies the processor. Commercial games and most SDK homebrew still require unimplemented hardware and system services. Unsupported commands can stop the program and show a diagnostic. If the program stops, capture the error, **PC** (guest instruction address), **OP** (instruction word) and BIOS status before opening the menu to quit. **NO FETCH** means the address could not be read as an instruction. For a standard syscall, **V1** shows the service register.
- BIN/CUE, CHD, compressed images and BIOS boot remain unsupported.

## Developer notes

The [core sources](../apex-app/src/main/cpp/apexps2/) build with CMake and the Android NDK. Each launch validates the ELF program headers, maps static load segments into 32 MiB of guest RAM and starts at the ELF entry point. The interpreter includes a 16 KiB scratchpad, branch delay slots and likely branches, checked arithmetic, integer division, variable shifts, unaligned word and doubleword transfers and a subset of 128-bit logical operations. HI/LO and HI1/LO1 are independent register pairs for integer transfers, multiplication, division and multiply-add. Packed unsigned addition and subtraction saturate each byte, halfword or word independently. It bounds CPU, DMA and drawing work per frame.

Graphics support covers one 320 × 240 software framebuffer, a simplified BGCOLOR clear, CSR vertical sync acknowledgement, GIF FIFO and normal GIF DMA. PACKED A+D packets can draw points and untextured sprites. Video runs at 60 frames per second. The core sends silent samples for timing.

The DualShock 2 layout has separate sticks, L3/R3 and a D-pad. ApexPS2 samples the pad once per frame. Homebrew can use two private calls until PS2 controller services are implemented.

- `syscall 0x4150` returns an active-high RetroPad mask in `v0`. When the D-pad is idle, left stick movements of at least 37.5% on either axis trigger the corresponding directions for older homebrew. Left and right are bits 6 and 7.
- `syscall 0x4151` returns the original button mask in `v0` (L3 and R3 are bits 14 and 15) and four signed 16-bit axes packed into `v1`. From low to high the fields are left X, left Y, right X and right Y. Positive values mean right or down.

Run the reproducible host test from the repository root with Python 3 and a C++17 compiler with sanitizer support.

```sh
bash tools/apexps2/check.sh
```

The test rebuilds the [Star Catch ELF](../tools/apexps2/star_catch.py) and [ISO](../tools/apexps2/star_catch_iso.py), compares both with the downloadable examples and runs the ELF through the libretro callbacks. The shared library unit tests verify that the ISO loader stages the exact same ELF and rejects malformed discs. Native tests also check malformed ELFs, CPU operations, fault addresses, memory and DMA bounds, input, scoring, reset and reload. A synthetic ROM exercises BIOS mapping and write protection without using console firmware. The Android workflow checks the packaged ARM64 core separately.
