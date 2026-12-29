#!/usr/bin/env python3
"""Fetch official Android Dolphin + Flycast binaries; normalize Dolphin Sys assets."""
import hashlib
import io
import os
import pathlib
import re
import subprocess
import urllib.request
import zipfile

ROOT = pathlib.Path(__file__).resolve().parents[1]
CORE = "https://buildbot.libretro.com/nightly/android/latest/arm64-v8a/dolphin_libretro_android.so.zip"
ASSETS = "https://buildbot.libretro.com/assets/system/Dolphin.zip"
DOLPHIN_SHA256 = "1a95fddee8e7cd345a4d4378eda1c410754531d17bfccde616536dfd441d639a"
SYS_SHA256 = "5b4cd9a5c3c6d6492bc044f69b3bc7bf14f8894233d7dc3755edc65503e93396"
APP = ROOT / "apex-app/src/main"
FLYCAST = "https://buildbot.libretro.com/nightly/android/latest/arm64-v8a/flycast_libretro_android.so.zip"
# Hard hash lock, fail-closed: the buildbot "latest" nightly is
# mutable, so a silent binary/source change must go red until a
# deliberate bump commit updates this constant (and provenance).
# Verified 2026-12-28: zip 5967329 bytes, .so 19447456 bytes,
# ELF AArch64, retro_* exports, 16K LOAD alignment.
FLYCAST_SHA256 = "863d00229a521f9f78ea29791845c36ba1c47cbecebbcc6c149904fa81a2e0e8"
FLYCAST_SIZE = 19447456


def download(url):
    print("Downloading", url, flush=True)
    with urllib.request.urlopen(url, timeout=90) as response:
        data = response.read(64 * 1024 * 1024 + 1)
    if not data or len(data) > 64 * 1024 * 1024:
        raise ValueError("Unexpected download size")
    return data


def flycast_binary(core_path):
    # Reuse only an exact match. CI and local builds share the same lock.
    if core_path.is_file() and core_path.stat().st_size == FLYCAST_SIZE:
        cached = core_path.read_bytes()
        if hashlib.sha256(cached).hexdigest() == FLYCAST_SHA256:
            return cached
    with zipfile.ZipFile(io.BytesIO(download(FLYCAST))) as archive:
        names = [name for name in archive.namelist()
                 if pathlib.PurePosixPath(name).name == "flycast_libretro_android.so"]
        if len(names) != 1:
            raise ValueError("Expected one Flycast library")
        info = archive.getinfo(names[0])
        if info.file_size != FLYCAST_SIZE:
            raise ValueError("Unexpected Flycast core size: %d" % info.file_size)
        return archive.read(info)


def prepare_flycast():
    core_path = APP / "jniLibs/arm64-v8a/libflycast_libretro_android.so"
    core_path.parent.mkdir(parents=True, exist_ok=True)
    binary = flycast_binary(core_path)
    if binary[:5] != b"\x7fELF\x02" or binary[5] != 1 or binary[18:20] != b"\xb7\x00":
        raise ValueError("Flycast binary is not little-endian AArch64 ELF")
    digest = hashlib.sha256(binary).hexdigest()
    if digest != FLYCAST_SHA256:
        raise ValueError(
            "Flycast nightly changed from hash lock: " + digest +
            " (deliberate bump: update FLYCAST_SHA256/FLYCAST_SIZE + provenance)")
    # Catch frontend key drift even when the binary itself still matches the lock.
    options = ROOT / "apex-shared/src/main/java/com/pheremsicario/apexrgs/lib/core/FlycastOptions.kt"
    keys = re.findall(r'const val \w+ = "((?:flycast|reicast)_\w+)"', options.read_text(encoding="utf-8"))
    missing = [key for key in keys if key.encode() + b"\0" not in binary]
    if not keys or missing:
        raise ValueError("Check Flycast option keys against the pinned core: " + repr(missing))
    core_path.write_bytes(binary)
    symbols = subprocess.check_output(["readelf", "--dyn-syms", "--wide", str(core_path)], text=True)
    for symbol in ("retro_init", "retro_load_game", "retro_run", "retro_set_environment",
                   "retro_serialize", "retro_unserialize", "retro_get_memory_data"):
        if not any(line.split()[-1:] == [symbol] and " UND " not in line for line in symbols.splitlines()):
            raise ValueError("Missing exported symbol: " + symbol)
    print("Flycast ARM64 SHA256:", digest)


def main():
    prepare_flycast()
    core_path = APP / "jniLibs/arm64-v8a/libdolphin_libretro_android.so"
    core_path.parent.mkdir(parents=True, exist_ok=True)
    if core_path.is_file() and hashlib.sha256(core_path.read_bytes()).hexdigest() == DOLPHIN_SHA256:
        binary = core_path.read_bytes()
    else:
        binary = download_dolphin()
    if hashlib.sha256(binary).hexdigest() != DOLPHIN_SHA256:
        raise ValueError("Dolphin binary changed. Review the new source and notices before updating the lock.")
    expected = os.environ.get("APEX_DOLPHIN_SHA256")
    if expected and expected.lower() != DOLPHIN_SHA256:
        raise ValueError("Dolphin binary differs from the requested release lock")
    prepare_system_files()
    core_path.write_bytes(binary)
    symbols = subprocess.check_output(["readelf", "--dyn-syms", "--wide", str(core_path)], text=True)
    for symbol in ("retro_init", "retro_load_game", "retro_run", "retro_set_environment"):
        if not any(line.split()[-1:] == [symbol] and " UND " not in line for line in symbols.splitlines()):
            raise ValueError("Missing exported symbol: " + symbol)
    print("Dolphin ARM64 SHA256:", DOLPHIN_SHA256)


def download_dolphin():
    with zipfile.ZipFile(io.BytesIO(download(CORE))) as archive:
        names = [name for name in archive.namelist()
                 if pathlib.PurePosixPath(name).name == "dolphin_libretro_android.so"]
        if len(names) != 1:
            raise ValueError("Expected one Dolphin library")
        info = archive.getinfo(names[0])
        if not 64 <= info.file_size <= 64 * 1024 * 1024:
            raise ValueError("Unexpected uncompressed Dolphin core size")
        binary = archive.read(info)
    if binary[:5] != b"\x7fELF\x02" or binary[5] != 1 or binary[18:20] != b"\xb7\x00":
        raise ValueError("Dolphin binary is not little-endian AArch64 ELF")
    return binary


def prepare_system_files():
    source_data = download(ASSETS)
    if hashlib.sha256(source_data).hexdigest() != SYS_SHA256:
        raise ValueError("Dolphin Sys assets changed. Review the new archive before updating the lock.")
    assets = APP / "assets"
    assets.mkdir(parents=True, exist_ok=True)
    buffer = io.BytesIO()
    total = 0
    seen = set()
    with zipfile.ZipFile(io.BytesIO(source_data)) as source:
        with zipfile.ZipFile(buffer, "w", compression=zipfile.ZIP_DEFLATED) as dest:
            for entry in source.infolist():
                parts = pathlib.PurePosixPath(entry.filename).parts
                if "Sys" not in parts or entry.is_dir():
                    continue
                relative = parts[parts.index("Sys") + 1:]
                if not relative or ".." in relative or any("\\" in part for part in relative):
                    raise ValueError("Invalid system file path")
                name = "/".join(relative)
                if name in seen:
                    raise ValueError("Duplicate system file: " + name)
                seen.add(name)
                total += entry.file_size
                if total > 128 * 1024 * 1024:
                    raise ValueError("Dolphin Sys archive exceeds size limit")
                # Fixed metadata keeps system files reproducible across builds.
                dest.writestr(zipfile.ZipInfo(name), source.read(entry), compress_type=zipfile.ZIP_DEFLATED)
    if not any(name.startswith("GameSettings/") for name in seen):
        raise ValueError("Dolphin Sys package missing GameSettings")
    data = buffer.getvalue()
    (assets / "dolphin-sys.zip").write_bytes(data)
    (assets / "dolphin-sys.sha256").write_text(hashlib.sha256(data).hexdigest() + "\n")
    print("Prepared", len(seen), "Dolphin system files; SHA256:", hashlib.sha256(data).hexdigest())


if __name__ == "__main__":
    main()
