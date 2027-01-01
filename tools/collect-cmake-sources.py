#!/usr/bin/env python3
"""Check out the Android CMake core sources, including nested pinned repositories."""
import argparse
import hashlib
import json
import os
from pathlib import Path
import re
import runpy
import subprocess

ROOT = Path(__file__).resolve().parents[1]
LOCK = ROOT / "docs/android-source-builds/reports.json"
NOTICE = re.compile(r"^(copying|licen[cs]e|notice|copyright|unlicen[sc]e)([._-]|$)", re.I)


def git(repo, *args):
    env = dict(os.environ, GIT_ALLOW_PROTOCOL="https", GIT_TERMINAL_PROMPT="0")
    return subprocess.check_output(["git", "-C", repo, *args], env=env).decode().strip()


def collect(core, source, output):
    records = json.loads(LOCK.read_text())
    ref = records["arm64-v8a/" + core + ".json"]
    review = runpy.run_path(str(ROOT / "tools/verify-source-reports.py"))
    review["check"](core, ref)
    revision = ref["source"]["revision"]
    url = ref["source"]["repository"]
    if not re.fullmatch(r"https://github.com/[\w.-]+/[\w.-]+", url):
        raise ValueError("Unexpected project")
    expected = {".": revision}
    for link in ref["submodules"]:
        sha, path = link.strip().split(" (")[0].split(" ", 1)
        if Path(path).is_absolute() or ".." in Path(path).parts:
            raise ValueError("Invalid submodule path")
        expected[path] = sha
    source.mkdir(parents=True, exist_ok=False)
    git(source, "init", "-q")
    git(source, "remote", "add", "origin", url + ".git")
    git(source, "fetch", "--quiet", "--depth=1", "origin", revision)
    git(source, "checkout", "--quiet", "--detach", revision)
    git(source, "submodule", "update", "--init", "--recursive", "--depth=1", "--jobs=4")
    actual = {".": git(source, "rev-parse", "HEAD")}
    for line in git(source, "submodule", "status", "--recursive").splitlines():
        sha, path = line.strip().split(" (")[0].split(" ", 1)
        actual[path] = sha
    if actual != expected:
        raise ValueError("Recursive checkout differs from compilation")
    output.mkdir(parents=True, exist_ok=False)
    manifest = {}
    for path, sha in sorted(actual.items()):
        repo = source / path
        remote = git(repo, "remote", "get-url", "origin")
        if not re.fullmatch(r"https://[\w.-]+/[\w./+-]+", remote):
            raise ValueError("Unexpected remote")
        notices = {}
        for row in git(repo, "ls-tree", "-rz", "--full-tree", "HEAD").split("\0"):
            if not row:
                continue
            meta, filename = row.split("\t", 1)
            mode, kind, blob = meta.split()
            if kind != "blob" or mode == "120000" or not NOTICE.match(Path(filename).name):
                continue
            data = (repo / filename).read_bytes()
            if not data:
                continue
            if hashlib.sha1(b"blob %d\0" % len(data) + data).hexdigest() != blob:
                raise ValueError("Checkout differs from Git " + filename)
            digest = hashlib.sha256(data).hexdigest()
            notices[filename] = dict(blob=blob, sha256=digest)
            (output / (digest + ".txt")).write_bytes(data)
        manifest[path] = dict(repository=remote, revision=sha, notices=notices)
    (output / "manifest.json").write_text(json.dumps(manifest, indent=2, sort_keys=True) + "\n")
    print(core, len(manifest), "repositories,", sum(len(r["notices"]) for r in manifest.values()), "notice files")


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("core", choices=("ppsspp", "flycast", "dolphin"))
    parser.add_argument("--checkout", type=Path, required=True)
    parser.add_argument("--notices", type=Path, required=True)
    args = parser.parse_args()
    collect(args.core, args.checkout, args.notices)
