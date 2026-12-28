#!/usr/bin/env python3
"""Prepare the audited ARM64 LRPS2 core and the read-only CHD scanner dependency."""
import argparse
import hashlib
import io
from pathlib import Path
import runpy
import tarfile
import tempfile
import urllib.request
import zipfile

ROOT = Path(__file__).resolve().parents[1]
NAME = "pcsx2_libretro_android.so"
URL = "https://buildbot.libretro.com/nightly/android/latest/arm64-v8a/" + NAME + ".zip"
CORE_HASH = "26da47b04b350b257b30805f0083d439de7526afb4e4e9b015047b579357532c"
CHD_REV = "72db197125ab29f1ef3bec4066884ec0e10851c8"
CHD_HASH = "e4978b4701cba7e429789c8db51af32c8b0032f85f51c140def49556eafd867d"


def fetch(url, archive):
    if archive:
        return Path(archive).read_bytes()
    with urllib.request.urlopen(url, timeout=90) as response:
        data = response.read(32 * 1024 * 1024)
    if not data or len(data) == 32 * 1024 * 1024:
        raise ValueError("Invalid download size")
    return data


def prepare_core(archive):
    target = ROOT / "apex-app/src/main/jniLibs/arm64-v8a" / ("lib" + NAME)
    if not archive and target.is_file() and hashlib.sha256(target.read_bytes()).hexdigest() == CORE_HASH:
        return
    with zipfile.ZipFile(io.BytesIO(fetch(URL, archive))) as z:
        if z.namelist() != [NAME] or z.getinfo(NAME).file_size != 10629016:
            raise ValueError("LRPS2 archive changed. Review the new nightly or supply the pinned --core-zip.")
        binary = z.read(NAME)
    if hashlib.sha256(binary).hexdigest() != CORE_HASH:
        raise ValueError("LRPS2 hash mismatch. Review the new nightly or supply the pinned --core-zip.")
    audit = runpy.run_path(str(ROOT / "tools/audit-native.py"))
    report = audit["inspect"](binary, "arm64-v8a", NAME)
    if not report["elf_16k_aligned"] or set(report["needed"]) != {"libdl.so", "libm.so", "libc.so"}:
        raise ValueError("Unexpected LRPS2 dependencies or alignment")
    for token in (b"v2.0.0-a28c11e", b"pcsx2_bios", b"pcsx2_renderer", b"Software (SW)", b"pcsx2/bios"):
        if token + b"\0" not in binary:
            raise ValueError("Missing LRPS2 setting or version: " + repr(token))
    target.parent.mkdir(parents=True, exist_ok=True)
    target.write_bytes(binary)
    print("LRPS2 ARM64", report["sha256"])


def prepare_chd(archive):
    dest = ROOT / "third_party/libchdr"
    marker = dest / ".apex-revision"
    if marker.is_file() and marker.read_text() == CHD_REV:
        return
    data = fetch("https://codeload.github.com/rtissera/libchdr/tar.gz/" + CHD_REV, archive)
    if hashlib.sha256(data).hexdigest() != CHD_HASH:
        raise ValueError("Unexpected libchdr source hash")
    dest.parent.mkdir(exist_ok=True)
    with tempfile.TemporaryDirectory(dir=dest.parent) as work:
        with tarfile.open(fileobj=io.BytesIO(data), mode="r:gz") as tar:
            tar.extractall(work, filter="data")
        src = Path(work) / ("libchdr-" + CHD_REV)
        (src / ".apex-revision").write_text(CHD_REV)
        src.rename(dest)
    print("libchdr", CHD_REV)


if __name__ == "__main__":
    parser = argparse.ArgumentParser()
    parser.add_argument("--core-zip")
    parser.add_argument("--chdr-archive")
    args = parser.parse_args()
    prepare_core(args.core_zip)
    prepare_chd(args.chdr_archive)
