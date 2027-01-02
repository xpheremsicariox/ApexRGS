"""Make a dependency and notice inventory without copying application or dependency binaries."""
import csv
import hashlib
import io
import json
import os
from pathlib import Path
import re
import xml.etree.ElementTree as ET
import zipfile

root = Path(os.environ["RUNNER_TEMP"])
cache = Path(os.environ.get("GRADLE_USER_HOME", Path.home() / ".gradle")) / "caches/modules-2/files-2.1"
out = root / "runtime-review"
texts = out / "texts"
texts.mkdir(parents=True)
records = []
files = []
markers = []
pattern = re.compile(r"^(?:notice|license|licence|copying|copyright|authors|unlicense)(?:[._-].*)?$", re.I)


def scan(z, coordinate, parent=""):
    for item in z.infolist():
        if item.is_dir():
            continue
        name = item.filename
        if name == "classes.jar" and not parent:
            with zipfile.ZipFile(io.BytesIO(z.read(item))) as jar:
                scan(jar, coordinate, "classes.jar/")
        if name.endswith(".version") and name.startswith("META-INF/"):
            markers.append([coordinate, name, z.read(item).decode().strip()])
        if pattern.fullmatch(Path(name).name) and 0 < item.file_size <= 2000000:
            data = z.read(item)
            if b"\x00" in data:
                continue
            sha = hashlib.sha256(data).hexdigest()
            (texts / (sha + ".txt")).write_bytes(data)
            files.append([coordinate, parent + name, sha])


for entry in json.loads((root / "runtime.json").read_text()):
    g, a, v = (entry[k] for k in ("group", "name", "version"))
    coordinate = f"{g}:{a}:{v}"
    binary = Path(entry["path"])
    if not binary.is_file():
        raise ValueError(coordinate)
    with binary.open("rb") as f:
        digest = hashlib.file_digest(f, "sha256").hexdigest()
    if zipfile.is_zipfile(binary):
        with zipfile.ZipFile(binary) as archive:
            scan(archive, coordinate)
    pom = next((cache / g / a / v).glob("*/*.pom"), None)
    declarations = []
    if pom:
        xml = ET.parse(pom)
        for license in xml.findall("./{*}licenses/{*}license"):
            declarations.append(" ".join((license.findtext("{*}name", ""), license.findtext("{*}url", ""))).strip())
    records.append([coordinate, binary.name, digest, hashlib.sha256(pom.read_bytes()).hexdigest() if pom else "",
                    " | ".join(declarations)])
if not records:
    raise ValueError("Empty release configuration")
for name, headers, rows in (
    ("libraries", ["module", "artifact", "sha256", "pom_sha256", "declared_license"], records),
    ("notices", ["module", "entry", "sha256"], files),
    ("markers", ["module", "entry", "version"], markers),
):
    with (out / (name + ".csv")).open("w", newline="") as f:
        writer = csv.writer(f, lineterminator="\n")
        writer.writerow(headers)
        writer.writerows(sorted(rows))
print(len(records), "release artifacts,", len(files), "notice entries,", len(markers), "version markers")
