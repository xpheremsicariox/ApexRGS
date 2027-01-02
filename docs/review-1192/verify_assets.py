"""Validate 1.19.2 licensing evidence against a local copy of the signed APK."""
import csv
import gzip
import hashlib
import json
import re
import sqlite3
import sys
import zipfile
from pathlib import Path

here = Path(__file__).resolve().parent
apk = Path(sys.argv[1])
sha = '5e1298040d6e8a8120c45e22d7d4aab35a2a11fb1974858e9f0b2cbac329113c'
with apk.open('rb') as f:
    assert hashlib.file_digest(f, 'sha256').hexdigest() == sha


def blob(data):
    return hashlib.sha1(b'blob %d\0' % len(data) + data).hexdigest()


with zipfile.ZipFile(apk) as z:
    assert b'4a91157c1f40c6c207033a1486880bbd57b69da7' in z.read('META-INF/version-control-info.textproto')
    db = z.read('assets/libretro-db.sqlite')
    assert blob(db) == '5ebd6edff6f5c0d895f056133194f1f62906d555'
    assert blob(z.read('assets/licenses/CC-BY-SA-4.0.txt')) == '7d4f96c54aa155a17387e64501c50b6a0469932c'
    s = sqlite3.connect(':memory:')
    s.deserialize(db)
    s.execute('PRAGMA query_only=ON')
    with (here / 'database-comparison.csv').open() as f:
        rows = list(csv.DictReader(f))
    assert len(rows) == 24 and all(r['ordered_match'] == 'True' for r in rows)
    assert dict(s.execute('SELECT system, count(*) FROM games GROUP BY system')) == {
        r['system']: int(r['app_rows']) for r in rows
    }
    assert sum(int(r['app_rows']) for r in rows) == 104073
    names = [n for n in z.namelist() if n.startswith('assets/cheats/')]
    assert len(names) == 14 and all(n.endswith('.idx') for n in names)
    lines = gzip.decompress(z.read('assets/cheats/ps2_disc.idx')).decode('ascii').splitlines()
    assert len(lines) == len(set(lines)) == 609
    matches = [re.fullmatch(r'(?:[A-Z]{4}-[0-9]{5}_)?([A-F0-9]{8})(?: \(Europe\))?', line) for line in lines]
    assert all(matches) and len({m[1] for m in matches}) == 590
    assert not any(n.lower().endswith(('.pnach', '.iso', '.chd', '.nes', '.gba', '.rom', '.bios')) for n in z.namelist())
    assert not any(n.endswith('_libretro_android.so') and 'armsx2' in n for n in z.namelist())
    output = []
    with (here / 'core-provenance.json').open() as f:
        inventory = json.load(f)['cores']
    for core, item in sorted(inventory.items()):
        notice = z.read('assets/licenses/' + item['license_file'])
        assert blob(notice) == item['license_git_blob']
        for abi, digest in item['binary_sha256'].items():
            file = f'lib/{abi}/lib{core}_libretro_android.so'
            data = z.read(file)
            assert hashlib.sha256(data).hexdigest() == digest
            if core == 'snes9x':
                assert b'This binary was not created with JMA support.' in data
        output.append([core, item['license_file'], item['license_url'], item['commercial_restriction'], len(item['binary_sha256'])])
    assert len(output) == 19 and sum(r[-1] for r in output) == 69
    with (here / 'verified-licenses.csv').open('w') as f:
        writer = csv.writer(f, lineterminator='\n')
        writer.writerow(['core', 'apk_notice', 'reference_url', 'noncommercial_flag', 'abi_files'])
        writer.writerows(output)
    print('Verified SQLite blob, CC BY-SA, PS2 identifier format, 19 license blobs and 69 core libraries.')
