# Phase 8.3 — alternative PS2 core

Play! still exits with SIGSEGV after 3 video callbacks and 1980 audio samples.
Start ARMSX2 integration with an isolated ARM64 binary preflight: verify ELF,
libretro exports, dependencies, alignment and hash. No BIOS or ROM is downloaded.
This does not yet add an engine selector or prove OpenGL ES runtime compatibility.
Next: verify exact source revision and license, graphics context negotiation,
BIOS and resource paths, then implement a separate engine configuration and saves.
Keep Play! available. Do not publish a new core before provenance review.
