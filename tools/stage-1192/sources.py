"""Collect pinned upstream reference sources for the 1.19.2 draft. Never execute archive contents."""
import concurrent.futures
import csv
import hashlib
import json
from pathlib import Path
import re
import subprocess
import sys
import zipfile

here = Path(__file__).resolve().parent
base = Path(sys.argv[1])
cache = base / 'sources'
cache.mkdir(exist_ok=True)
with (here / 'sources.csv').open() as f:
    rows = list(csv.DictReader(f))
index = {r['archive']: r for r in rows}
assert len(index) == 115 and len(rows) == 121
ref = '9d255840f28a9ee1dc0d19b9ccf18fb94cc474ff'


def fetch(row):
    repo = row['repository'].rstrip('/')
    revision = row['revision']
    assert re.fullmatch('[0-9a-f]{40}', revision)
    assert re.fullmatch(r'https://(github\.com|gitlab\.com|gitlab\.freedesktop\.org)/[\w.+-]+/[\w.+-]+', repo)
    path = cache / (revision + '.tar.gz')
    if not path.exists():
        if repo.startswith('https://github.com/'):
            url = repo.replace('github.com', 'codeload.github.com') + '/tar.gz/' + revision
        else:
            url = f"{repo}/-/archive/{revision}/{repo.split('/')[-1]}-{revision}.tar.gz"
        subprocess.run(['curl', '--proto', '=https', '-fsSL', '--retry', '3', '--max-time', '240',
                        '--max-filesize', '500000000', '-o', path, url], check=True)
    with path.open('rb') as f:
        if hashlib.file_digest(f, 'sha256').hexdigest() != row['sha256']:
            raise ValueError(row['archive'])
    return path


def reference(name):
    return subprocess.check_output(['git', 'show', ref + ':' + name])


with concurrent.futures.ThreadPoolExecutor(4) as pool:
    files = dict(zip(index, pool.map(fetch, index.values()), strict=True))
out = base / 'out' / 'ApexRGS-1.19.2-core-source-candidates.zip'
sums = {}
with zipfile.ZipFile(out, 'w') as bundle:
    def add(name, data):
        sums[name] = hashlib.sha256(data).hexdigest()
        bundle.writestr(zipfile.ZipInfo(name), data)

    for name in ('README.md', 'sources.csv', 'trees.json'):
        add(name, (here / name).read_bytes())
    for name in ('COPYING', 'NOTICE.md', 'config/core-sources.json', 'docs/core-provenance.json',
                 'docs/build-366-submodules.csv', 'docs/SOURCE-BUILDS.md', 'docs/android-source-builds/reports.json',
                 'docs/android-source-builds/comparison.csv', 'tools/build-cmake-core.py', 'tools/build-source-cores.py',
                 'tools/audit-native.py', 'tools/collect-jni-sources.py', 'tools/collect-cmake-sources.py',
                 'tools/verify-source-reports.py', 'tools/test-source-cores.py'):
        add('reference-builds/' + name, reference(name))
    for name, path in sorted(files.items()):
        with path.open('rb') as source, bundle.open(zipfile.ZipInfo(name), 'w') as target:
            while block := source.read(1024 * 1024):
                target.write(block)
        sums[name] = index[name]['sha256']
    bundle.writestr(zipfile.ZipInfo('SHA256SUMS'), ''.join(f'{v}  {k}\n' for k, v in sorted(sums.items())))
with zipfile.ZipFile(out) as bundle:
    for name, digest in sums.items():
        with bundle.open(name) as f:
            assert hashlib.file_digest(f, 'sha256').hexdigest() == digest, name
print('Verified', len(sums), 'source kit entries')
