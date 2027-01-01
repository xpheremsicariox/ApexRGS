#!/usr/bin/env python3
"""Record exact build inputs and unresolved distribution requirements. Not legal certification."""
import argparse
import hashlib
import json
import re
from pathlib import Path
import subprocess
import sys
import tarfile
import zipfile

ROOT = Path(__file__).resolve().parents[1]
FRONTEND = ROOT / "third_party/libretrodroid"
INVENTORY = ROOT / "docs/core-provenance.json"
PATCH = ROOT / "tools/libretrodroid-shared-context.json"


def git(path, *args):
    return subprocess.check_output(["git", "-C", str(path), *args])


def digest(path):
    h = hashlib.sha256()
    with path.open("rb") as stream:
        for chunk in iter(lambda: stream.read(1024 * 1024), b""):
            h.update(chunk)
    return h.hexdigest()


def git_revision(path):
    return git(path, "rev-parse", "HEAD").decode().strip()


def core_id(filename):
    return Path(filename).name.removeprefix("lib").removesuffix("_libretro_android.so")


RELEASE_CHECKS = (
    "complete_corresponding_source", "all_component_notices_verified",
    "distribution_license_compatibility_reviewed", "assets_rights_verified",
    "recipient_source_access_verified",
)


def release_blockers(inventory):
    checks = inventory["release_checks"]
    blockers = [k for k in dict.fromkeys((*RELEASE_CHECKS, *checks)) if checks.get(k) is not True]
    if not inventory["cores"]:
        blockers.append("empty core inventory")
    for name, item in inventory["cores"].items():
        # An embedded prefix or the commit of a reference license cannot clear a core.
        if item.get("status") != "verified" or not re.fullmatch("[0-9a-f]{40}", item.get("source_revision") or ""):
            blockers.append("core:" + name)
    return blockers


def check_core_set(libraries, inventory):
    """Bind the review to the exact core files and ABI coverage, including missing variants."""
    expected = {}
    for name, record in inventory["cores"].items():
        if not record["binary_sha256"]:
            raise ValueError("No reviewed binaries for " + name)
        for abi, checksum in record["binary_sha256"].items():
            expected[f"lib/{abi}/lib{name}_libretro_android.so"] = (abi, checksum)
    for item in libraries:
        path = item["file"]
        if not path.endswith("_libretro_android.so"):
            continue
        if expected.pop(path, None) != (item["abi"], item["sha256"]):
            raise ValueError("Unexpected, duplicated or changed core. Review the build input: " + path)
    if expected:
        raise ValueError("Reviewed core files missing: " + ", ".join(sorted(expected)))


def check_apk_cores(apk, inventory):
    """Recheck a downloaded APK without a checkout of the upstream native projects."""
    libraries = []
    with zipfile.ZipFile(apk) as archive:
        for entry in archive.infolist():
            if not entry.filename.endswith("_libretro_android.so"):
                continue
            name = core_id(entry.filename)
            record = inventory["cores"].get(name)
            if not record or entry.file_size > 256 * 1024 * 1024:
                raise ValueError("Unexpected core file: " + entry.filename)
            raw = archive.read(entry)
            marker = record.get("revision_hint") or record["version_hint"]
            if not marker or marker.encode("ascii") not in raw:
                raise ValueError("Missing recorded core marker: " + entry.filename)
            if record.get("revision_hint") and "/blob/" + marker not in record["license_url"]:
                raise ValueError("License revision does not match the embedded prefix: " + name)
            libraries.append({"file": entry.filename, "abi": Path(entry.filename).parent.name,
                              "sha256": hashlib.sha256(raw).hexdigest()})
    check_core_set(libraries, inventory)
    print("Matched", len(libraries), "core binaries across", len(inventory["cores"]), "projects.")
    print("Matching binaries and version strings do not establish corresponding source.")


def archive_sources(output):
    app = output / "ApexRGS-app-source.tar.gz"
    subprocess.run(["git", "-C", str(ROOT), "archive", "--format=tar.gz",
                    "--prefix=ApexRGS/", "--output=" + str(app), "HEAD"], check=True)
    native = output / "LibretroDroid-patched-source.tar.gz"
    tracked = git(FRONTEND, "ls-files", "--recurse-submodules", "-z").decode().split("\0")
    manifest = json.loads(PATCH.read_text())
    files = {p for p in tracked if p}
    files.update(item["path"] for item in manifest.get("additions", []))
    with tarfile.open(native, "w:gz") as tar:
        for filename in sorted(files):
            path = FRONTEND / filename
            if path.is_file() or path.is_symlink():
                tar.add(path, arcname="LibretroDroid/" + filename, recursive=False)
            elif not path.is_dir():
                raise FileNotFoundError(path)
    chd = ROOT / "third_party/libchdr"
    if not (chd / ".apex-revision").is_file():
        raise ValueError("Prepare the CHD reader before recording its source")
    scanner = output / "libchdr-source.tar.gz"
    with tarfile.open(scanner, "w:gz") as tar:
        tar.add(chd, arcname="libchdr")
    return {path.name: digest(path) for path in (app, native, scanner)}


def audit(apk, native_report, output, inventory):
    report = json.loads(native_report.read_text())
    if report["apk_sha256"] != digest(apk):
        raise ValueError("APK and native compatibility report do not match")
    if git_revision(ROOT / "apex-cores") != inventory["binary_collection"]["revision"]:
        raise ValueError("Unexpected bundled-core collection revision")
    if git_revision(FRONTEND) != inventory["native_frontend"]["revision"]:
        raise ValueError("Unexpected LibretroDroid revision")
    check_core_set(report["libraries"], inventory)
    packaged = []
    for item in report["libraries"]:
        if not item["file"].endswith("_libretro_android.so"):
            continue
        name = core_id(item["file"])
        record = inventory["cores"].get(name)
        if record is None:
            raise ValueError("Uninventoried emulator core: " + name)
        row = dict(item, core=name, provenance=record)
        if name in ("dolphin", "flycast"):
            source = ROOT / "apex-app/src/main/jniLibs/arm64-v8a" / Path(item["file"]).name
            row["matches_prepared_binary"] = digest(source) == item["sha256"]
        else:
            source = (ROOT / "apex-cores" / ("lemuroid_core_" + name) /
                      "src/main/jniLibs" / item["abi"] / Path(item["file"]).name)
            row["matches_pinned_collection"] = source.is_file() and digest(source) == item["sha256"]
        if not row.get("matches_prepared_binary", row.get("matches_pinned_collection")):
            raise ValueError("Packaged core differs from build input: " + item["file"])
        packaged.append(row)
    if not packaged:
        raise ValueError("No emulator cores found")
    with zipfile.ZipFile(apk) as bundle:
        assets = {entry.filename: {"bytes": entry.file_size}
                  for entry in bundle.infolist() if not entry.is_dir()
                  and not entry.filename.startswith(("lib/", "res/"))
                  and not entry.filename.endswith(".dex")}
        suspicious = sorted(name for name in assets if Path(name).suffix.lower() in
                            {".iso", ".chd", ".cue", ".rom", ".bios", ".gba", ".nds", ".nes", ".sfc"})
    blockers = release_blockers(inventory)
    return {
        "status": "TEST_ONLY_NOT_CLEARED_FOR_RELEASE" if blockers else "INVENTORY_CHECKS_PASSED",
        "apk_sha256": report["apk_sha256"],
        "app_revision": git_revision(ROOT),
        "core_collection_revision": git_revision(ROOT / "apex-cores"),
        "native_frontend_revision": git_revision(FRONTEND),
        "native_submodules": git(FRONTEND, "submodule", "status", "--recursive").decode().splitlines(),
        "patch_manifest_sha256": digest(PATCH),
        "source_snapshot_hashes": archive_sources(output),
        "native_libraries": report["libraries"],
        "cores": packaged,
        "assets": assets,
        "rom_like_asset_paths_for_manual_review": suspicious,
        "release_blockers": blockers,
        "chd_revision": (ROOT / "third_party/libchdr/.apex-revision").read_text().strip(),
        "warning": "Source snapshots cover app, patched frontend and CHD reader, NOT complete core corresponding source.",
    }


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    mode = parser.add_mutually_exclusive_group()
    mode.add_argument("--check-release", action="store_true")
    mode.add_argument("--check-cores", type=Path, metavar="APK", help="Compare emulator binaries with the review")
    parser.add_argument("--apk", type=Path)
    parser.add_argument("--native-report", type=Path)
    parser.add_argument("--output", type=Path)
    args = parser.parse_args()
    inventory = json.loads(INVENTORY.read_text())
    if args.check_cores:
        check_apk_cores(args.check_cores, inventory)
        return
    if args.check_release:
        subprocess.run([sys.executable, str(ROOT / "tools/verify-notices.py")], check=True)
        blockers = release_blockers(inventory)
        print("Release compliance blockers:", ", ".join(blockers) or "none recorded")
        if blockers:
            raise SystemExit(1)
        return
    if not all((args.apk, args.native_report, args.output)):
        parser.error("Provide --apk, --native-report and --output")
    args.output.mkdir(parents=True, exist_ok=True)
    report = audit(args.apk, args.native_report, args.output, inventory)
    (args.output / "build-provenance.json").write_text(json.dumps(report, indent=2) + "\n")
    print("Recorded", len(report["cores"]), "ABI/core binaries.", report["status"])


if __name__ == "__main__":
    main()
