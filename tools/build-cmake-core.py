#!/usr/bin/env python3
"""Compile one isolated Libretro Android CMake target from its reviewed Git revision."""
import argparse
import hashlib
import json
import os
from pathlib import Path
import re
import runpy
import subprocess
import tempfile

ROOT = Path(__file__).resolve().parents[1]
PROJECTS = {
    "ppsspp": ("28.2.13676358", ["-DUSE_SYSTEM_LIBPNG=OFF"]),
    "flycast": ("29.0.14206865", ["-DUSE_OPENMP=OFF", "-DANDROID_WEAK_API_DEFS=ON"]),
    "dolphin": ("29.0.14206865", ["-DENABLE_LTO=ON"]),
}


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("core", choices=PROJECTS)
    parser.add_argument("abi")
    parser.add_argument("--sdk", type=Path, required=True)
    parser.add_argument("--output", type=Path, required=True)
    parser.add_argument("--jobs", type=int, default=3)
    args = parser.parse_args()
    record = json.loads((ROOT / "docs/core-provenance.json").read_text())["cores"][args.core]
    if args.abi not in record["binary_sha256"]:
        parser.error("Architecture is not in the current app")
    repo = record["candidate_source"]
    revision = record["license_url"].removeprefix(repo + "/blob/").partition("/")[0]
    if not re.fullmatch(r"https://github.com/[\w.-]+/[\w.-]+", repo) or not re.fullmatch("[0-9a-f]{40}", revision):
        parser.error("Expected a pinned source revision")
    version, options = PROJECTS[args.core]
    ndk = args.sdk.resolve() / "ndk" / version
    toolchain = ndk / "build/cmake/android.toolchain.cmake"
    if not toolchain.is_file():
        parser.error("Missing Android NDK " + version)
    target = args.core + "_libretro"
    with tempfile.TemporaryDirectory() as tmp:
        root = Path(tmp)
        source = root / "source"
        build = root / "build"
        env = {"HOME": tmp, "PATH": "/usr/bin:/bin", "LANG": "C", "SOURCE_DATE_EPOCH": "1609459200",
               "GIT_ALLOW_PROTOCOL": "https", "GIT_TERMINAL_PROMPT": "0"}

        def run(*cmd, capture=False):
            return subprocess.run(cmd, cwd=root, env=env, check=True, text=True,
                                  stdout=subprocess.PIPE if capture else None).stdout

        def git(*cmd):
            return run("git", "-C", source, *cmd, capture=True).strip()

        run("git", "init", "-q", source)
        git("remote", "add", "origin", repo + ".git")
        git("fetch", "-q", "--depth=1", "origin", revision)
        git("checkout", "-q", "--detach", revision)
        license_path = record["license_url"].split("/blob/" + revision + "/")[1]
        if git("rev-parse", "HEAD") != revision or git("rev-parse", "HEAD:" + license_path) != record["license_git_blob"]:
            raise ValueError("Review the source and license")
        git("submodule", "update", "--init", "--recursive", "--depth=1", "--jobs=4")
        modules = git("submodule", "status", "--recursive").splitlines()
        if any(line.startswith(("-", "+", "U")) for line in modules):
            raise ValueError("Incomplete dependency checkout")
        flags = ["-DLIBRETRO=ON", "-DCMAKE_BUILD_TYPE=Release", "-DANDROID_PLATFORM=android-21",
                 "-DCMAKE_TOOLCHAIN_FILE=" + str(toolchain), "-DANDROID_STL=c++_static",
                 "-DANDROID_ABI=" + args.abi, "-DANDROID_SUPPORT_FLEXIBLE_PAGE_SIZES=ON",
                 "-DCMAKE_SHARED_LINKER_FLAGS=-Wl,-z,max-page-size=16384",
                 "-DCMAKE_C_FLAGS=-ffile-prefix-map=" + tmp + "=/src",
                 "-DCMAKE_CXX_FLAGS=-ffile-prefix-map=" + tmp + "=/src", *options]
        run("cmake", "-S", source, "-B", build, "-G", "Ninja", *flags)
        run("cmake", "--build", build, "--target", target, "--parallel", str(args.jobs))
        lib, = [p for p in build.rglob(target + "*.so") if p.name in (target + ".so", target + "_android.so")]
        run(ndk / "toolchains/llvm/prebuilt/linux-x86_64/bin/llvm-strip", lib)
        filename = "lib" + target + "_android.so"
        inspect = runpy.run_path(str(ROOT / "tools/audit-native.py"))["inspect"]
        info = inspect(lib.read_bytes(), args.abi, "lib/" + args.abi + "/" + filename)
        if not info["elf_16k_aligned"] or info["build_notes"]["ndk_build"] != version.split(".")[-1]:
            raise ValueError("Review toolchain or page alignment")
        result = {"status": "candidate", "source": {"repository": repo, "revision": revision},
                  "ndk": version, "submodules": modules, "library": info,
                  "flags": [s.replace(tmp, "$WORK").replace(str(ndk), "$NDK") for s in flags],
                  "builder_sha256": hashlib.sha256(Path(__file__).read_bytes()).hexdigest()}
        args.output.mkdir(parents=True, exist_ok=False)
        (args.output / filename).write_bytes(lib.read_bytes())
        (args.output / (args.core + ".json")).write_text(json.dumps(result, indent=2) + "\n")


if __name__ == "__main__":
    main()
