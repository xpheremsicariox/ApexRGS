#!/usr/bin/env python3
"""Stage the pinned ndk-build inputs for offline inspection and rebuilding."""
import argparse
import hashlib
import json
from pathlib import Path
import runpy
import tempfile
import zipfile

ROOT = Path(__file__).resolve().parents[1]
BUILDER = runpy.run_path(str(ROOT / "tools/build-source-cores.py"))
FILES = ("config/core-sources.json", "docs/core-provenance.json", "tools/build-source-cores.py",
         "tools/audit-native.py", "docs/SOURCE-BUILDS.md", "COPYING", "NOTICE.md")


def collect(cache, output):
    cache.mkdir(parents=True, exist_ok=True)
    inventory = json.loads((ROOT / "docs/core-provenance.json").read_text())
    lock = json.loads(BUILDER["LOCK"].read_text())
    archives = {}
    for name, spec in sorted(lock.items()):
        path = BUILDER["prepare"](name, spec, inventory, cache)
        archives["sources/" + name + ".tar.gz"] = path
    # Work on the output volume so a failed download or full disk never leaves
    # a file at the requested destination that looks complete.
    with tempfile.TemporaryDirectory(dir=output.parent) as staging:
        temp = Path(staging) / "sources.zip"
        with zipfile.ZipFile(temp, "w") as z:
            sums = []
            for name, path in {**archives, **{n: ROOT / n for n in FILES}}.items():
                data = path.read_bytes()
                digest = hashlib.sha256(data).hexdigest()
                if name in archives and lock[path.name.removesuffix(".tar.gz")]["sha256"] != digest:
                    raise ValueError("Source changed while packing " + name)
                sums.append(digest + "  " + name + "\n")
                z.writestr(zipfile.ZipInfo(name), data)
            z.writestr(zipfile.ZipInfo("SHA256SUMS"), "".join(sums))
        with zipfile.ZipFile(temp) as z:
            if z.testzip() is not None:
                raise ValueError("Invalid source package")
        output.hardlink_to(temp)
    print("Packed", len(archives), "JNI source archives. CMake and frontend sources are separate.")


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--cache", type=Path, required=True)
    parser.add_argument("output", type=Path)
    args = parser.parse_args()
    collect(args.cache, args.output)
