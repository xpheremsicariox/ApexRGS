#!/usr/bin/env python3
"""Audit native APK contents and optionally preflight alternative PS2 cores."""
import argparse
import hashlib
import io
import json
from pathlib import Path
import struct
import subprocess
import tempfile
import urllib.request
import zipfile

ABI = {"arm64-v8a": (2, 183), "armeabi-v7a": (1, 40), "x86_64": (2, 62), "x86": (1, 3)}
REQUIRED = {"retro_init", "retro_deinit", "retro_api_version", "retro_load_game",
            "retro_unload_game", "retro_run", "retro_set_environment",
            "retro_get_system_info", "retro_get_system_av_info", "retro_reset"}
MAX = 128 * 1024 * 1024
BASE = "https://buildbot.libretro.com/nightly/android/latest/arm64-v8a/"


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
    for i in range(count):
        row = struct.unpack_from(fmt, data, phoff + i * entsize)
        if row[0] == 1:
            aligns.append(row[-1])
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
            "needed": dependencies}


def audit_apk(path):
    libraries, assets = [], {}
    with zipfile.ZipFile(path) as apk:
        for entry in apk.infolist():
            parts = entry.filename.split("/")
            if len(parts) == 3 and parts[0] == "lib" and parts[1] in ABI and parts[2].endswith(".so"):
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


def probe_ps2(cores=("pcee2", "armsx2")):
    result = []
    for core in cores:
        name = core + "_libretro_android.so"
        url = BASE + name + ".zip"
        with urllib.request.urlopen(url, timeout=90) as response:
            data = response.read(MAX + 1)
        if not data or len(data) > MAX:
            raise ValueError("Unexpected download size: " + core)
        with zipfile.ZipFile(io.BytesIO(data)) as archive:
            entries = [entry for entry in archive.infolist()
                       if Path(entry.filename).name == name and not entry.is_dir()]
            if len(entries) != 1 or entries[0].file_size > MAX:
                raise ValueError("Invalid core archive: " + core)
            item = inspect(archive.read(entries[0]), "arm64-v8a", name)
            item["source"] = url
            result.append(item)
    return result


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("apk", nargs="?", type=Path)
    parser.add_argument("--probe-ps2", action="store_true")
    parser.add_argument("--ps2-core", choices=("pcee2", "armsx2"), action="append")
    parser.add_argument("--output", type=Path)
    args = parser.parse_args()
    if not args.apk and not args.probe_ps2:
        parser.error("Supply an APK or --probe-ps2")
    report = audit_apk(args.apk) if args.apk else {}
    if args.probe_ps2:
        report["ps2_candidates"] = probe_ps2(args.ps2_core or ("pcee2", "armsx2"))
    payload = json.dumps(report, indent=2) + "\n"
    if args.output:
        args.output.write_text(payload)
    else:
        print(payload, end="")


if __name__ == "__main__":
    main()
