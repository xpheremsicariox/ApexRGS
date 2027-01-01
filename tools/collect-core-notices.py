#!/usr/bin/env python3
"""Collect exact upstream notice texts for review. Does not grant distribution approval."""
import argparse
import concurrent.futures
import csv
import hashlib
import json
from pathlib import Path
import re
import subprocess
import tempfile
import zipfile

ROOT = Path(__file__).resolve().parents[1]
INDEX = ROOT / "docs/core-notice-files.csv"


def check_entry(item, core, content):
    repo = core["candidate_source"]
    revision = core["license_url"].split("/blob/")[1].split("/")[0]
    path = item["file"]
    if (not re.fullmatch(r"[A-Za-z0-9_./+-]+", path) or ".." in path.split("/") or path.startswith("/")
            or item["upstream"] != repo + "/blob/" + revision + "/" + path):
        raise ValueError("Notice path differs from pin: " + path)
    blob = hashlib.sha1(b"blob %d\0" % len(content) + content).hexdigest()
    if not content or blob != item["blob"] or hashlib.sha256(content).hexdigest() != item["sha256"]:
        raise ValueError("Notice differs from pin: " + path)


def collect(directory, output):
    cores = json.loads((ROOT / "docs/core-provenance.json").read_text())["cores"]
    with INDEX.open() as stream:
        rows = list(csv.DictReader(stream))
    if {item["project"] for item in rows} != set(cores):
        raise ValueError("Notice index does not cover the project list")
    if not {c["license_url"] for c in cores.values()} <= {item["upstream"] for item in rows}:
        raise ValueError("Missing upstream license")
    titles = [item["project"] + "/" + item["file"] for item in rows]
    if len(set(titles)) != len(rows):
        raise ValueError("Duplicate notice")

    def read(item):
        core = cores[item["project"]]
        if directory:
            path = directory / item["project"] / item["file"]
            if not path.resolve().is_relative_to(directory.resolve()):
                raise ValueError("Unexpected path")
            data = path.read_bytes()
        else:
            if not re.fullmatch(r"https://github.com/[\w.-]+/[\w.-]+/blob/[a-f0-9]{40}/[a-zA-Z0-9_./+-]+",
                                item["upstream"]):
                raise ValueError("Expected pinned GitHub reference")
            url = item["upstream"].replace("github.com/", "raw.githubusercontent.com/", 1).replace("/blob/", "/", 1)
            data = subprocess.check_output(["curl", "--proto", "=https", "-fsS", "--max-time", "45",
                                            "--max-filesize", "2000000", "--retry", "2", url])
        check_entry(item, core, data)
        return data

    with concurrent.futures.ThreadPoolExecutor(3) as pool:
        bodies = list(pool.map(read, rows))
    with tempfile.TemporaryFile() as temp:
        with zipfile.ZipFile(temp, "w") as archive:
            for name, body in [("index.csv", INDEX.read_bytes()), *zip(titles, bodies)]:
                archive.writestr(zipfile.ZipInfo(name), body, compress_type=zipfile.ZIP_DEFLATED)
        temp.seek(0)
        payload = temp.read()
    with output.open("xb") as dest:
        dest.write(payload)
    print("Verified", len(rows), "documents from", len(cores), "projects.", hashlib.sha256(payload).hexdigest())


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--local", type=Path, help="Read <project>/<upstream path> from this directory offline")
    parser.add_argument("output", type=Path)
    args = parser.parse_args()
    collect(args.local, args.output)
