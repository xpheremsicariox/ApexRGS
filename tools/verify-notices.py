#!/usr/bin/env python3
"""Check the license texts recipients can actually open in Settings."""
import argparse
import hashlib
import re
import json
from pathlib import Path
from zipfile import ZipFile

ROOT = Path(__file__).resolve().parents[1]
APP = ROOT / "apex-app/src/main"
NOTICES = APP / "assets/licenses"
ABOUT = APP / "java/com/pheremsicario/apexrgs/app/mobile/feature/settings/general/ApexRgsAbout.kt"


def verify(apk=None):
    texts = {p.name: p.read_bytes() for p in NOTICES.glob("*.txt")}
    for name, original in (("NOTICE.txt", "NOTICE.md"), ("ApexRGS-GPLv3.txt", "COPYING")):
        if texts.get(name) != (ROOT / original).read_bytes():
            raise ValueError("Outdated notice: " + name)
    required = {"Core-credits.txt", "MPL-2.0.txt", "Flycast-GPLv2.txt", "Genesis-Plus-GX.txt", "Snes9x.txt", "FinalBurn-Neo.txt",
                "MAME-2003-Plus.txt", "Dolphin-COPYING.txt", "LibretroDroid-GPLv3.txt",
                "Oboe-LICENSE.txt", "libchdr.txt", "libchdr-components.txt",
                "Apache-2.0.txt", "CC-BY-SA-4.0.txt", "Legacy-dependency-notices.txt"}
    if missing := required - texts.keys():
        raise ValueError("Required notices missing: " + repr(sorted(missing)))
    inventory = json.loads((ROOT / "docs/core-provenance.json").read_text())
    credits = texts["Core-credits.txt"].decode("utf-8")
    for core, item in inventory["cores"].items():
        url = item["license_url"]
        if not re.fullmatch(r"https://github.com/[^/]+/[^/]+/blob/[0-9a-f]{40}/.+", url):
            raise ValueError("Unpinned core license: " + core)
        name = item["license_file"]
        data = texts.get(name, b"")
        blob = hashlib.sha1(b"blob %d\0" % len(data) + data).hexdigest()
        if not data or blob != item["license_git_blob"]:
            raise ValueError("Upstream license differs from the reviewed Git blob: " + core)
        if not url.startswith(item["candidate_source"] + "/blob/"):
            raise ValueError("License and source repositories disagree: " + core)
        if f"{core}\n{url}\n{name}\n" not in credits:
            raise ValueError("Missing core license reference: " + core)
    for name, expected in inventory["supplemental_notices"].items():
        if hashlib.sha256(texts.get(name, b"")).hexdigest() != expected:
            raise ValueError("Component notices changed: " + name)
    links = re.findall(r'\bto "([^"]+\.txt)"', ABOUT.read_text())
    if sorted(links) != sorted(texts):
        raise ValueError("About menu and notices disagree: " + repr(set(links) ^ texts.keys()))
    for name, text in texts.items():
        # Preserve the upstream FB Neo file byte for byte, including its Latin-1 copyright sign.
        encoding = "latin-1" if name == "Upstream-fbneo.txt" else "utf-8"
        if not text.decode(encoding).strip():
            raise ValueError("Empty notice: " + name)
    if apk:
        with ZipFile(apk) as archive:
            for name, data in texts.items():
                path = "assets/licenses/" + name
                if archive.namelist().count(path) != 1 or archive.read(path) != data:
                    raise ValueError("Missing or modified notice: " + name)
    print("Verified", len(texts), "notices and About links", "in " + str(apk) if apk else "in source")


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("apk", type=Path, nargs="?")
    verify(parser.parse_args().apk)
