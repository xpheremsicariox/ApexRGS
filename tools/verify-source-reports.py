#!/usr/bin/env python3
"""Compare isolated Android build records with the current core inventory."""
import argparse
import csv
import hashlib
import json
from pathlib import Path
import re
import runpy
import sys

ROOT = Path(__file__).resolve().parents[1]
JNI = json.loads((ROOT / "config/core-sources.json").read_text())
CMAKE = runpy.run_path(str(ROOT / "tools/build-cmake-core.py"))["PROJECTS"]
NDK = runpy.run_path(str(ROOT / "tools/build-source-cores.py"))["NDK"]
CORES = json.loads((ROOT / "docs/core-provenance.json").read_text())["cores"]
with (ROOT / "docs/build-366-submodules.csv").open() as stream:
    MODULES = list(csv.DictReader(stream))


def check(name, report):
    ref = CORES[name]
    library = report["library"]
    abi = library["abi"]
    old = ref["binary_sha256"][abi]
    repo = ref["candidate_source"]
    revision = ref["license_url"].split("/blob/")[1].split("/")[0]
    if name in JNI:
        script = "build-source-cores.py"
        ndk = NDK
        source = JNI[name]
        if "https://github.com/" + source["repository"] != repo or source["revision"] != revision:
            raise ValueError("Source lock drift")
    else:
        script = "build-cmake-core.py"
        ndk = CMAKE[name][0]
        source = {"repository": repo, "revision": revision}
        modules = {}
        for line in report["submodules"]:
            commit, path = line.strip().split(" ", 1)
            path = path.split(" (")[0]
            if not re.fullmatch("[0-9a-f]{40}", commit) or path in modules:
                raise ValueError("Invalid submodule state")
            modules[path] = commit
        expected = {r["path"]: r["gitlink_commit"] for r in MODULES
                    if r["core"] == name and r["candidate_commit"] == revision}
        if not expected or not expected.items() <= modules.items():
            raise ValueError("Top-level submodule mismatch")
    builder = hashlib.sha256((ROOT / "tools" / script).read_bytes()).hexdigest()
    notes = library["build_notes"]
    if (report["status"] != "candidate" or report["source"] != source
            or report["builder_sha256"] != builder or report["ndk"] != ndk
            or notes["ndk_build"] != ndk.split(".")[-1] or notes["android_api"] != 21
            or library["file"] != f"lib/{abi}/lib{name}_libretro_android.so"
            or library["elf_16k_aligned"] is not True or library["bytes"] <= 0
            or not re.fullmatch("[a-f0-9]{64}", library["sha256"])):
        raise ValueError(f"Record mismatch for {name} {abi}")
    return name, abi, revision, ndk, old, library["sha256"]


def verify(directory):
    expected = {(name, abi) for name, core in CORES.items() for abi in core["binary_sha256"]}
    rows = {}
    for path in directory.rglob("*.json"):
        report = json.loads(path.read_text())
        row = check(path.stem, report)
        key = row[:2]
        if key in rows:
            raise ValueError(f"Duplicate record {key}")
        lib = path.with_name(Path(report["library"]["file"]).name)
        if lib.exists() and hashlib.sha256(lib.read_bytes()).hexdigest() != row[-1]:
            raise ValueError(f"Binary mismatch {key}")
        rows[key] = row
    if rows.keys() != expected:
        raise ValueError(f"Missing records {sorted(expected - rows.keys())}")
    return sorted(rows.values())


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("reports", type=Path, help="Tree of extracted reports with one <core>.json per ABI")
    records = verify(parser.parse_args().reports)
    writer = csv.writer(sys.stdout, lineterminator="\n")
    writer.writerow(["core", "abi", "candidate_revision", "ndk", "current_sha256", "candidate_sha256"])
    writer.writerows(records)
