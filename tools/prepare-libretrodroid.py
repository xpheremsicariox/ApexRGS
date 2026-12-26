#!/usr/bin/env python3
"""Prepare a reproducible LibretroDroid checkout without modifying upstream history."""
import hashlib
import json
from pathlib import Path
import subprocess
import tempfile

ROOT = Path(__file__).resolve().parents[1]
MANIFEST = ROOT / "tools/libretrodroid-shared-context.json"
DEST = ROOT / "third_party/libretrodroid"
UPSTREAM = "https://github.com/Swordfish90/LibretroDroid.git"


def git(path, *args):
    subprocess.run(["git", "-C", str(path), *args], check=True)


def main():
    raw = MANIFEST.read_bytes()
    manifest = json.loads(raw)
    digest = hashlib.sha256(raw)
    for item in manifest["additions"]:
        if "source" in item:
            item["content"] = (MANIFEST.parent / item["source"]).read_text(encoding="utf-8")
            digest.update(item["content"].encode("utf-8"))
    stamp = digest.hexdigest()
    marker = DEST / ".apexrgs-patch"
    if DEST.exists():
        if marker.is_file() and marker.read_text().strip() == stamp:
            return
        raise SystemExit(f"Remove the generated checkout {DEST} and run this script again.")

    DEST.parent.mkdir(parents=True, exist_ok=True)
    with tempfile.TemporaryDirectory(prefix=".libretrodroid-", dir=DEST.parent) as tmp:
        checkout = Path(tmp) / "source"
        subprocess.run(["git", "clone", "--no-checkout", "--filter=blob:none", UPSTREAM, str(checkout)], check=True)
        git(checkout, "checkout", "--detach", manifest["base"])
        git(checkout, "submodule", "update", "--init", "--recursive", "--depth", "1")
        for edit in manifest["edits"]:
            path = checkout / edit["path"]
            source = path.read_text(encoding="utf-8")
            for old, new in edit["replacements"]:
                if source.count(old) != 1:
                    raise RuntimeError(f"Unexpected upstream content: {path}: {old[:80]}")
                source = source.replace(old, new, 1)
            source += edit.get("append", "")
            path.write_text(source, encoding="utf-8")
        for item in manifest["additions"]:
            path = checkout / item["path"]
            if path.exists():
                raise RuntimeError(f"Unexpected upstream file: {path}")
            path.write_text(item["content"], encoding="utf-8")
        (checkout / ".apexrgs-patch").write_text(stamp + "\n")
        checkout.rename(DEST)
    print(f"Prepared LibretroDroid {manifest['base']} with shared EGL context support.")


if __name__ == "__main__":
    main()
