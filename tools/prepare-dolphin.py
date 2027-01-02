#!/usr/bin/env python3
"""Restore the exact Dolphin, Dolphin Sys and Flycast inputs from the signed Android package."""
import hashlib
import os
import pathlib
import re
import subprocess
import tempfile
import urllib.request
import zipfile

ROOT = pathlib.Path(__file__).resolve().parents[1]
APP = ROOT / "apex-app/src/main"
APK_ASSET = "repos/xpheremsicariox/ApexRGS/releases/assets/988957978"
APK_SHA256 = "8b13480efe84bd4512ec0665b2776a162e4c33a87854ef823ee51fc287401e15"
BUILD_318_SHA256 = "3d2f4865247c6c5203f028d9cae28d0846881664465fd1accb11f243c9bf13e0"
# The old ZIP is optional for developers who kept an offline copy.
LEGACY_PACK_SHA256 = "3f69e15756b2d3272423f6790ee098fc80a6572568fb1caf81b0611ba1538c9a"
LEGACY_APK_SHA256 = "b38f5ab8c9dc7a6daddbfa7b05cb84a09c921213d195cc5ba674f0fd909422dc"
DOLPHIN_SHA256 = "1a95fddee8e7cd345a4d4378eda1c410754531d17bfccde616536dfd441d639a"
FLYCAST_SHA256 = "863d00229a521f9f78ea29791845c36ba1c47cbecebbcc6c149904fa81a2e0e8"
# This is the normalized Sys ZIP inside the APK, not Libretro's source archive.
SYS_SHA256 = "2f02cfad4e62e0f72edb7368c806bfecc6dea4cf55db0effd8cdd18ef3e39b62"
DOLPHIN = "lib/arm64-v8a/libdolphin_libretro_android.so"
FLYCAST = "lib/arm64-v8a/libflycast_libretro_android.so"
SYS = "assets/dolphin-sys.zip"
INPUTS = {
    DOLPHIN: (15014296, DOLPHIN_SHA256),
    FLYCAST: (19447456, FLYCAST_SHA256),
    SYS: (3246915, SYS_SHA256),
}


def output_path(name):
    return APP / name.replace("lib/", "jniLibs/", 1)


def verified_copy(source, dest, size, expected):
    """Bound the transfer and verify the entire archive before parsing it."""
    digest = hashlib.sha256()
    remaining = size
    while remaining:
        chunk = source.read(min(1024 * 1024, remaining))
        if not chunk:
            raise ValueError("Incomplete core input archive")
        digest.update(chunk)
        dest.write(chunk)
        remaining -= len(chunk)
    if source.read(1) or digest.hexdigest() != expected:
        raise ValueError("Unexpected core input archive size or SHA-256")
    dest.seek(0)


def restore_inputs():
    # Read only the three pinned inputs. Never execute the APK or copy application code.
    current = os.environ.get("APEX_BUILD_APK")
    local = os.environ.get("APEX_BUILD_318_APK")
    legacy = os.environ.get("APEX_BUILD_308_ZIP")
    with tempfile.TemporaryFile() as apk:
        if current or local:
            with open(current or local, "rb") as source:
                if current:
                    verified_copy(source, apk, 182237332, APK_SHA256)
                else:
                    verified_copy(source, apk, 241637951, BUILD_318_SHA256)
        elif legacy:
            with tempfile.TemporaryFile() as pack, open(legacy, "rb") as source:
                verified_copy(source, pack, 241595858, LEGACY_PACK_SHA256)
                with zipfile.ZipFile(pack) as archive, archive.open("ApexRGS.apk") as entry:
                    verified_copy(entry, apk, 241554278, LEGACY_APK_SHA256)
        else:
            print("Restoring pinned inputs from ApexRGS 1.19.2", flush=True)
            accept = "application/octet-stream"
            if os.environ.get("GITHUB_ACTIONS") and os.environ.get("GH_TOKEN"):
                # gh handles release redirects without forwarding authentication to storage.
                with subprocess.Popen(["gh", "api", "-H", "Accept: " + accept, APK_ASSET],
                                      stdout=subprocess.PIPE) as download:
                    try:
                        verified_copy(download.stdout, apk, 182237332, APK_SHA256)
                    finally:
                        download.stdout.close()
                    if download.wait():
                        raise RuntimeError("Could not retrieve the pinned release asset")
            else:
                request = urllib.request.Request("https://api.github.com/" + APK_ASSET,
                                                 headers={"Accept": accept})
                with urllib.request.urlopen(request, timeout=120) as source:
                    verified_copy(source, apk, 182237332, APK_SHA256)
        with zipfile.ZipFile(apk) as archive:
            return {name: archive.read(name) for name in INPUTS}


def verify_library(name, data):
    if data[:6] != b"\x7fELF\x02\x01" or data[18:20] != b"\xb7\x00":
        raise ValueError(f"{name} is not little-endian AArch64 ELF")
    required = ["retro_init", "retro_load_game", "retro_run", "retro_set_environment"]
    if name == FLYCAST:
        required.extend(["retro_serialize", "retro_unserialize", "retro_get_memory_data"])
        options = ROOT / "apex-shared/src/main/java/com/pheremsicario/apexrgs/lib/core/FlycastOptions.kt"
        keys = re.findall(r'const val \w+ = "((?:flycast|reicast)_\w+)"', options.read_text(encoding="utf-8"))
        missing = [key for key in keys if key.encode() + b"\0" not in data]
        if not keys or missing:
            raise ValueError("Check Flycast option keys against the pinned core: " + repr(missing))
    symbols = subprocess.check_output(["readelf", "--dyn-syms", "--wide", str(output_path(name))], text=True)
    for symbol in required:
        if not any(line.split()[-1:] == [symbol] and " UND " not in line for line in symbols.splitlines()):
            raise ValueError(f"{name} missing exported symbol: {symbol}")


def main():
    expected = os.environ.get("APEX_DOLPHIN_SHA256")
    if expected and expected.lower() != DOLPHIN_SHA256:
        raise ValueError("Dolphin binary differs from the requested release lock")

    inputs = {}
    for name, (size, digest) in INPUTS.items():
        path = output_path(name)
        if path.is_file() and path.stat().st_size == size:
            data = path.read_bytes()
            if hashlib.sha256(data).hexdigest() == digest:
                inputs[name] = data
    if len(inputs) != len(INPUTS):
        inputs = restore_inputs()
        for name, (size, digest) in INPUTS.items():
            data = inputs[name]
            if len(data) != size or hashlib.sha256(data).hexdigest() != digest:
                raise ValueError("Core input differs from lock: " + name)
        for name, data in inputs.items():
            path = output_path(name)
            path.parent.mkdir(parents=True, exist_ok=True)
            path.write_bytes(data)

    for name in (FLYCAST, DOLPHIN):
        verify_library(name, inputs[name])
    with zipfile.ZipFile(output_path(SYS)) as archive:
        if not any(name.startswith("GameSettings/") for name in archive.namelist()):
            raise ValueError("Dolphin Sys package missing GameSettings")
    output_path("assets/dolphin-sys.sha256").write_text(SYS_SHA256 + "\n")
    print("Verified pinned Flycast, Dolphin and Dolphin Sys files.")


if __name__ == "__main__":
    main()
