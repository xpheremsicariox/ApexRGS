#!/usr/bin/env python3
"""Build isolated Android core candidates. No APK changes, signing or publication."""
import argparse
import hashlib
import json
import os
from pathlib import Path
import re
import runpy
import subprocess
import tarfile
import tempfile

ROOT = Path(__file__).resolve().parents[1]
AUDIT = runpy.run_path(str(ROOT / "tools/audit-native.py"))
LOCK = ROOT / "config/core-sources.json"
NDK = "28.2.13676358"
EPOCH = "1609459200"


def digest(data):
    return hashlib.sha256(data).hexdigest()


def verify_source(name, spec, inventory, archive):
    ref = inventory["cores"][name]
    repo = "https://github.com/" + spec["repository"]
    revision = spec["revision"]
    if (repo != ref["candidate_source"] or not re.fullmatch("[0-9a-f]{40}", revision)
            or not ref["license_url"].startswith(repo + "/blob/" + revision + "/")):
        raise ValueError("Source differs from reviewed candidate: " + name)
    if digest(archive.read_bytes()) != spec["sha256"]:
        raise ValueError("Unexpected source archive: " + name)


def prepare(name, spec, inventory, sources):
    archive = sources / (name + ".tar.gz")
    if not archive.exists():
        url = "https://codeload.github.com/{repository}/tar.gz/{revision}".format(**spec)
        with tempfile.NamedTemporaryFile(dir=sources) as download:
            subprocess.run(["curl", "--proto", "=https", "--fail", "--silent", "--show-error",
                            "--location", "--max-time", "180", "--retry", "2", "--max-filesize",
                            "100000000", url], check=True, stdout=download)
            temp = Path(download.name)
            verify_source(name, spec, inventory, temp)
            os.link(temp, archive)
    verify_source(name, spec, inventory, archive)
    return archive


def extract(archive, work, spec, record):
    with tarfile.open(archive) as bundle:
        members = []
        for member in bundle:
            # FBNeo includes Mac framework links that the Android target never uses.
            if member.issym() and "/projectfiles/xcode/Sparkle.framework/" in member.name:
                continue
            if not (member.isfile() or member.isdir()):
                raise ValueError("Unsupported source link or special entry")
            members.append(member)
        bundle.extractall(work, members=members, filter="data")
    source, = work.iterdir()
    license_path = record["license_url"].split("/blob/" + spec["revision"] + "/")[1]
    data = (source / license_path).read_bytes()
    blob = hashlib.sha1(b"blob %d\0" % len(data) + data).hexdigest()
    if blob != record["license_git_blob"]:
        raise ValueError("License does not match pinned Git blob")
    return source / spec["jni"]


def build(name, spec, record, archive, args, work):
    jni = extract(archive, work, spec, record)
    # Source archives have no .git directory. Supply the revision to ndk-build
    # explicitly so the parent app's revision never appears as the core version.
    flags = [
        "NDK_PROJECT_PATH=..", "APP_BUILD_SCRIPT=Android.mk", "NDK_APPLICATION_MK=Application.mk",
        "APP_ABI=" + args.abi, "APP_PLATFORM=android-21", "APP_OPTIM=release", "NDK_DEBUG=0",
        "APP_SUPPORT_FLEXIBLE_PAGE_SIZES=true", 'GIT_VERSION=" ' + spec["revision"][:12] + '"',
        "NDK_OUT=" + str(work / "obj"), "NDK_LIBS_OUT=" + str(work / "libs"),
        # LLD includes debug paths when calculating the build ID before ndk-build strips DWARF.
        "APP_CFLAGS=-ffile-prefix-map=" + str(work) + "=/src -ffile-prefix-map=" + str(args.ndk) + "=/ndk -g0",
    ]
    if args.abi in ("armeabi-v7a", "x86"):
        # NDK flexible page sizes default to 4 KiB on 32-bit targets.
        flags.append("APP_LDFLAGS=-Wl,-z,max-page-size=16384")
    if name == "gambatte":  # Uses std::auto_ptr, removed in C++17.
        flags.append("APP_CPPFLAGS=-std=c++14")
    if name == "mupen64plus_next_gles3":
        flags.append("GLES3=1")
    env = {"HOME": str(work), "PATH": "/usr/bin:/bin", "LANG": "C", "TMPDIR": str(work),
           "SOURCE_DATE_EPOCH": EPOCH, "GIT_CEILING_DIRECTORIES": str(work)}
    command = [str(args.ndk / "ndk-build"), "-j" + str(args.jobs), *flags]
    subprocess.run(command, cwd=jni, env=env, check=True)
    library, = (work / "libs" / args.abi).glob("*.so")
    data = library.read_bytes()
    filename = "lib" + name + "_libretro_android.so"
    info = AUDIT["inspect"](data, args.abi, "lib/" + args.abi + "/" + filename)
    notes = info["build_notes"]
    if not info["elf_16k_aligned"] or notes["android_api"] != 21 or notes["ndk_build"] != NDK.split(".")[-1]:
        raise ValueError(f"Unexpected metadata for {name}: {notes}, alignment {info['load_alignments']}")
    allowed = {"libc.so", "libz.so", "libdl.so", "liblog.so", "libm.so", "libandroid.so"}
    if name == "mupen64plus_next_gles3":
        allowed.update({"libGLESv3.so", "libEGL.so"})
        if "libGLESv3.so" not in info["needed"]:
            raise ValueError("Expected the GLES3 variant")
    if set(info["needed"]) - allowed:
        raise ValueError("Inspect additional runtime dependencies: " + repr(info["needed"]))
    result = {"status": "candidate", "source": spec, "ndk": NDK, "source_date_epoch": EPOCH,
              "flags": [s.replace(str(work), "$WORK").replace(str(args.ndk), "$NDK") for s in flags], "library": info,
              "builder_sha256": digest(Path(__file__).read_bytes())}
    (args.output / filename).write_bytes(data)
    (args.output / (name + ".json")).write_text(json.dumps(result, indent=2) + "\n")
    print("Checked", filename, args.abi, info["sha256"], flush=True)


def main():
    lock = json.loads(LOCK.read_text())
    inventory = json.loads((ROOT / "docs/core-provenance.json").read_text())
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--ndk", required=True, type=Path)
    parser.add_argument("--abi", choices=sorted(AUDIT["ABI"]), required=True)
    parser.add_argument("--sources", required=True, type=Path)
    parser.add_argument("--output", required=True, type=Path)
    parser.add_argument("--jobs", type=int, default=2)
    parser.add_argument("--core", action="append", choices=sorted(lock))
    args = parser.parse_args()
    args.ndk = args.ndk.resolve()
    props = (args.ndk / "source.properties").read_text()
    if not re.search(r"^Pkg\.Revision\s*=\s*" + re.escape(NDK) + r"\s*$", props, re.M):
        parser.error("Use Android NDK " + NDK)
    if args.jobs < 1:
        parser.error("Set --jobs to a positive number")
    args.sources.mkdir(parents=True, exist_ok=True)
    args.output.mkdir(parents=True, exist_ok=False)
    failed = []
    for name in args.core or sorted(lock):
        try:
            spec = lock[name]
            archive = prepare(name, spec, inventory, args.sources)
            with tempfile.TemporaryDirectory() as work:
                build(name, spec, inventory["cores"][name], archive, args, Path(work))
        except (ValueError, OSError, tarfile.TarError, subprocess.CalledProcessError) as err:
            print("Failed", name, err, flush=True)
            failed.append(name)
    if failed:
        raise SystemExit("Incomplete candidate set: " + ", ".join(failed))


if __name__ == "__main__":
    main()
