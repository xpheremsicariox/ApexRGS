#!/usr/bin/env python3
"""Prepare the read-only CHD scanner. No PS2 engine is included in the APK."""
import argparse
import hashlib
import io
from pathlib import Path
import tarfile
import tempfile
import urllib.request

ROOT = Path(__file__).resolve().parents[1]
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
    parser.add_argument("--chdr-archive")
    args = parser.parse_args()
    prepare_chd(args.chdr_archive)
