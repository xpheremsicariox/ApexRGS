# ApexPS2 homebrew preview

ApexPS2 is an original, source-built emulator core inside ApexRGS. The first goal is to run small PS2 Emotion Engine programs that draw directly through the Graphics Synthesizer. The Android app supplies the library, controls and video through its existing LibretroDroid frontend.

## Try Star Catch

1. Create a folder called `PS2` or `PlayStation 2` directly inside your selected games folder.
2. Save [StarCatch.elf](../examples/ps2/StarCatch.elf) in that folder. On GitHub use **Download raw file**. Keep the file uncompressed.
3. Refresh your library and open **PlayStation 2 · Homebrew (experimental)**.
4. Launch **StarCatch**. Move the paddle with the **left stick** or **D-pad**. Star Catch only uses horizontal movement. The right stick and L3/R3 have no action in this game. Catch falling stars to light the ten bars across the top. A miss clears the streak. Use **Restart** to start over.

The demo needs no BIOS. It runs its game logic as guest instructions and uses the experimental ApexPS2 digital input call. It is intended for this core. The first build has no sound, memory cards, save states or fast-forward.

## Compatibility boundary

- Only standalone `.elf` files under an exact PS2 folder name qualify. Keep PS1, PSP and PS2 folders side by side. Paths nested inside another PlayStation system are skipped.
- The scanner checks the ELF header for little-endian 32-bit MIPS executables with the R5900 machine flag. It never selects this system by game title, serial, shared disc format or an old library row.
- A matching header identifies the processor, not whether the program can run. Most existing SDK-based homebrew needs kernel and IOP services that this preview lacks. Unsupported commands can stop the program and show a diagnostic. Open the game menu to quit.
- Commercial games and ISO, BIN/CUE, CHD and compressed images remain unsupported. Renaming a disc image will not convert it. There is no BIOS boot path, PS2 operating system or external emulator dependency.

## Developer notes

The [core sources](../apex-app/src/main/cpp/apexps2/) build with CMake and the Android NDK. Each launch validates the ELF program headers, maps static load segments into 32 MiB of guest RAM and starts at the ELF entry point. The scalar interpreter implements a subset of EE instructions, including delayed branches, loads and stores. It bounds CPU, DMA and drawing work per frame.

Graphics support covers one 320 × 240 software framebuffer, a simplified BGCOLOR clear, CSR vertical sync acknowledgement, GIF FIFO and normal GIF DMA. PACKED A+D packets can draw points and untextured sprites. Video runs at 60 frames per second. The core sends silent samples for timing.

The DualShock 2 layout has separate sticks, L3/R3 and a D-pad. ApexPS2 samples the pad once per frame. Homebrew can use two private calls until PS2 controller services are implemented.

- `syscall 0x4150` returns an active-high RetroPad mask in `v0`. When the D-pad is idle, left stick movements of at least 37.5% on either axis trigger the corresponding directions for older homebrew. Left and right are bits 6 and 7.
- `syscall 0x4151` returns the original button mask in `v0` (L3 and R3 are bits 14 and 15) and four signed 16-bit axes packed into `v1`. From low to high the fields are left X, left Y, right X and right Y. Positive values mean right or down.

Run the reproducible host test from the repository root with Python 3 and a C++17 compiler with sanitizer support.

```sh
bash tools/apexps2/check.sh
```

The test rebuilds Star Catch from [its source](../tools/apexps2/star_catch.py), compares the bytes with the downloadable example and runs the guest through the libretro callbacks. It also checks malformed ELFs, branch delay slots, memory bounds, DMA bounds, input, scoring, reset and reload. The Android workflow checks the packaged ARM64 core separately.
