"""Read only the indexed license text from each pinned archive."""
import csv
import hashlib
from pathlib import Path
import sys
import tarfile

base = Path(sys.argv[1])
here = Path(__file__).resolve().parent
dest = base / 'documents'
dest.mkdir(exist_ok=True)
index = {}
with (here / 'notices.csv').open() as stream:
    for row in csv.DictReader(stream):
        index.setdefault(row['revision'], {})[row['notice_path']] = row['sha256']
for revision, wanted in index.items():
    with tarfile.open(base / 'sources' / (revision + '.tar.gz'), 'r|gz') as tar:
        for member in tar:
            path = member.name.partition('/')[2]
            if path in wanted:
                assert member.isfile() and member.size < 10000000
                data = tar.extractfile(member).read()
                h = hashlib.sha256(data).hexdigest()
                assert h == wanted.pop(path)
                (dest / (h + '.txt')).write_bytes(data)
            if not wanted:
                break
    assert not wanted
