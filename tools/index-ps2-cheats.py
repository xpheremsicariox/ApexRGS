"""Build the PS2 filename index from two recursive GitHub tree JSON files."""
import gzip
import json
import re
import sys
from pathlib import Path

SOURCES = [
    ("xs1l3n7x/pcsx2_cheats_collection", "6cb57b55939f47dd91a157bfb6cdc7fd157a780c"),
    ("complicatiion/pcsx2_europe_cheats_collection", "9886a7a771e38d7ba65cf5826544ddc846d78b55"),
]
PATTERN = re.compile(r"cheats/((?:[A-Z]{4}-[0-9]{5}_)?([A-F0-9]{8}))\.pnach")
INDEX = Path(__file__).resolve().parents[1] / "apex-app/src/main/assets/cheats/ps2_disc.idx"


def main(paths):
    if len(paths) != len(SOURCES):
        raise SystemExit("Supply the main and Europe GitHub tree files, in that order")
    entries = set()
    seen = set()
    for path, (repo, revision) in zip(paths, SOURCES):
        tree = json.loads(Path(path).read_text(encoding="utf-8"))
        url = f"https://api.github.com/repos/{repo}/git/trees/{revision}"
        if tree["url"] != url or tree["sha"] != revision or tree["truncated"]:
            raise ValueError(f"Expected complete tree for {url}?recursive=1")
        current = set()
        for item in tree["tree"]:
            match = PATTERN.fullmatch(item["path"])
            if item["type"] == "blob" and match and match[2] not in seen:
                entries.add(match[1] + (" (Europe)" if repo == SOURCES[1][0] else ""))
                current.add(match[2])
        if not current:
            raise ValueError(f"No new PS2 releases from {repo}")
        seen.update(current)
    data = ("\n".join(sorted(entries)) + "\n").encode("ascii")
    INDEX.write_bytes(gzip.compress(data, mtime=0))
    print(f"{len(entries)} files for {len(seen)} distinct executable CRCs")


if __name__ == "__main__":
    main(sys.argv[1:])
