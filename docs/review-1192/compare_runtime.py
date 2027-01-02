"""Match packaged version files to the independently resolved release runtime."""
from pathlib import Path
import csv
import hashlib
import sys
import zipfile
from collections import defaultdict

root = Path(__file__).resolve().parent / 'runtime'
assert (root / 'app-revision.txt').read_text().strip() == '4a91157c1f40c6c207033a1486880bbd57b69da7'
with (root / 'markers.csv').open() as f:
    sources = defaultdict(set)
    for r in csv.DictReader(f):
        sources[(r['entry'], r['version'])].add(r['module'])
with (root / 'notices.csv').open() as f:
    notices = list(csv.DictReader(f))
for r in notices:
    assert hashlib.sha256((root / 'texts' / (r['sha256'] + '.txt')).read_bytes()).hexdigest() == r['sha256']
with zipfile.ZipFile(sys.argv[1]) as z:
    versions = [(n, z.read(n).decode().strip()) for n in z.namelist() if n.endswith('.version')]
    bundled = {hashlib.sha256(z.read(n)).hexdigest() for n in z.namelist()
               if n.startswith('assets/licenses/') or n.endswith(('/NOTICE', '/LICENSE.txt'))}
with (root / 'apk-markers.csv').open('w') as stream:
    w = csv.writer(stream, lineterminator='\n')
    w.writerow(['path', 'version', 'matching_modules'])
    for n, version in sorted(versions):
        w.writerow([n, version, ' | '.join(sorted(sources[n, version]))])
missing = [(n, v) for n, v in versions if not sources[n, v]]
print('Signed version markers:', len(versions), 'unmatched:', len(missing), missing[:8])
print('Notice entries:', len(notices), 'unique:', len(set(r['sha256'] for r in notices)))
print('Exact notice file matches:', sum(r['sha256'] in bundled for r in notices))
with (root / 'libraries.csv').open() as f:
    libs = list(csv.DictReader(f))
print('External artifacts:', len(libs), 'without direct license declarations:', sum(not r['declared_license'] for r in libs))
assert not missing and len(versions) == 106 and len(libs) == 170
