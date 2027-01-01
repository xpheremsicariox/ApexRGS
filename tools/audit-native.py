#!/usr/bin/env python3
"""Audit native APK contents."""
import argparse
import hashlib
import json
from pathlib import Path
import struct
import subprocess
import tempfile
import zipfile

ABI = {"arm64-v8a": (2, 183), "armeabi-v7a": (1, 40), "x86_64": (2, 62), "x86": (1, 3)}
REQUIRED = {"retro_init", "retro_deinit", "retro_api_version", "retro_load_game",
            "retro_unload_game", "retro_run", "retro_set_environment",
            "retro_get_system_info", "retro_get_system_av_info", "retro_reset"}
MAX = 128 * 1024 * 1024


def build_notes(segment):
    """Read GNU and Android ELF notes without loading or running the library."""
    metadata = {}
    pos = 0
    while pos + 12 <= len(segment):
        namesz, descsz, kind = struct.unpack_from("<III", segment, pos)
        pos += 12
        start = (pos + namesz + 3) & ~3
        if start + descsz > len(segment):
            raise ValueError("Truncated ELF note")
        owner = segment[pos:pos + namesz].rstrip(b"\0")
        desc = segment[start:start + descsz]
        pos = (start + descsz + 3) & ~3
        if owner == b"GNU" and kind == 3 and 0 < descsz <= 64:
            metadata["gnu_build_id"] = desc.hex()
        if owner == b"Android" and kind == 1 and descsz >= 4:
            metadata["android_api"] = struct.unpack_from("<I", desc)[0]
            if descsz >= 132:
                for key, offset in (("ndk_version", 4), ("ndk_build", 68)):
                    value = desc[offset:offset + 64].split(b"\0", 1)[0]
                    metadata[key] = value.decode("ascii", errors="replace")
    return metadata


def inspect(data, abi, name):
    if len(data) < 64 or data[:4] != b"\x7fELF" or data[5] != 1:
        raise ValueError(f"{name}: invalid little-endian ELF")
    cls, machine = ABI[abi]
    if data[4] != cls or struct.unpack_from("<HH", data, 16) != (3, machine):
        raise ValueError(f"{name}: wrong ABI or ELF type")
    if cls == 2:
        phoff = struct.unpack_from("<Q", data, 32)[0]
        entsize, count = struct.unpack_from("<HH", data, 54)
        fmt = "<IIQQQQQQ"
    else:
        phoff = struct.unpack_from("<I", data, 28)[0]
        entsize, count = struct.unpack_from("<HH", data, 42)
        fmt = "<IIIIIIII"
    if not count or entsize < struct.calcsize(fmt) or phoff + count * entsize > len(data):
        raise ValueError(f"{name}: invalid program headers")
    aligns = []
    notes = {}
    for i in range(count):
        row = struct.unpack_from(fmt, data, phoff + i * entsize)
        if row[0] == 1:
            aligns.append(row[-1])
        elif row[0] == 4:  # PT_NOTE
            offset, size = (row[2], row[5]) if cls == 2 else (row[1], row[4])
            if offset + size > len(data):
                raise ValueError(f"{name}: truncated ELF note segment")
            notes.update(build_notes(data[offset:offset + size]))
    if not aligns:
        raise ValueError(f"{name}: missing LOAD segments")
    with tempfile.TemporaryDirectory() as tmp:
        lib = Path(tmp) / "library.so"
        lib.write_bytes(data)
        dynamic = subprocess.check_output(["readelf", "-dW", str(lib)], text=True)
        dependencies = [line.split("[", 1)[1].split("]", 1)[0]
                        for line in dynamic.splitlines() if "(NEEDED)" in line]
        if "_libretro" in name:
            symbols = subprocess.check_output(["readelf", "--dyn-syms", "--wide", str(lib)], text=True)
            exports = {parts[-1].split("@")[0] for line in symbols.splitlines()
                       if len(parts := line.split()) >= 8 and parts[6] != "UND"}
            missing = sorted(REQUIRED - exports)
            if missing:
                raise ValueError(f"{name}: missing libretro exports {missing}")
    return {"file": name, "abi": abi, "bytes": len(data),
            "sha256": hashlib.sha256(data).hexdigest(), "load_alignments": aligns,
            "elf_16k_aligned": all(x >= 16384 for x in aligns),
            "needed": dependencies, "build_notes": notes}


def audit_apk(path):
    libraries, assets = [], {}
    with zipfile.ZipFile(path) as apk:
        for entry in apk.infolist():
            parts = entry.filename.split("/")
            if len(parts) == 3 and parts[0] == "lib" and parts[1] in ABI and parts[2].endswith(".so"):
                if parts[2] in {"libcitra_libretro_android.so", "libdesmume_libretro_android.so",
                                "libmelonds_libretro_android.so"}:
                    raise ValueError("Retired handheld engine in APK: " + entry.filename)
                if entry.file_size > MAX:
                    raise ValueError("Library exceeds audit size limit: " + entry.filename)
                libraries.append(inspect(apk.read(entry), parts[1], entry.filename))
            elif entry.filename in ("assets/dolphin-sys.zip", "assets/dolphin-sys.sha256"):
                assets[entry.filename] = hashlib.sha256(apk.read(entry)).hexdigest()
    if not libraries:
        raise ValueError("No packaged native libraries found")
    return {"apk_sha256": hashlib.sha256(path.read_bytes()).hexdigest(),
            "libraries": libraries, "assets": assets,
            "unaligned_16k": [lib["file"] for lib in libraries if not lib["elf_16k_aligned"]]}


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("apk", type=Path)
    parser.add_argument("--output", type=Path)
    args = parser.parse_args()
    report = audit_apk(args.apk)
    payload = json.dumps(report, indent=2) + "\n"
    if args.output:
        args.output.write_text(payload)
    else:
        print(payload, end="")


if __name__ == "__main__":
    main()
