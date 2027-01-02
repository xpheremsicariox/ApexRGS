"""Build source and notice companion for the exact release input, without signing material."""
from pathlib import Path
import csv
import hashlib
import json
import subprocess
import sys
import zipfile

base = Path(sys.argv[1])
here = Path(__file__).resolve().parent
candidate = base / 'candidate'
out = base / 'out'
apk = out / 'ApexRGS-1.19.2.apk'
kit = out / 'ApexRGS-1.19.2-sources-and-notices.zip'
p = candidate / 'provenance'
report = json.loads((p / 'build-provenance.json').read_text())
target = '4a91157c1f40c6c207033a1486880bbd57b69da7'
assert report['app_revision'] == target
sums = {}
with zipfile.ZipFile(kit, 'w') as z:
    def add(name, data):
        assert name not in sums
        sums[name] = hashlib.sha256(data).hexdigest()
        z.writestr(zipfile.ZipInfo(name), data)

    add('README.md', b"""# ApexRGS 1.19.2 for Android

Source revision 4a91157c1f40c6c207033a1486880bbd57b69da7 in xpheremsicariox/ApexRGS. The release variant uses the permanent Android ID com.pheremsicario.apexrgs. Installation and save migration are covered in INSTALL.txt.

The sources directory holds the app build scripts and code, patched LibretroDroid and libchdr. The app repository contains its public Android debug keystore. The release signing key stays private. The build record describes the unsigned input. The signed report covers the final APK.

The licenses directory contains the offline notices shipped in the APK. For additional component notices, look up the SHA-256 in notices.csv and open the matching text in references. Optional components and other platforms are included for reference. The matching Git revisions and archive paths are in sources.csv. See the separate core source candidate ZIP for the source projects and comparison build instructions.

The 69 core files match build 410. Historical binary provenance, component distribution terms and asset rights remain under review. The listed core projects are candidate sources. ARMSX2 is downloaded separately. See NOTICE.md for project credits and links.
""")
    for name in ('COPYING', 'NOTICE.md', 'docs/RELEASE-NOTES.md', 'docs/core-provenance.json',
                 'config/apexrgs-release.sha256', 'tools/check-apk-id.sh', 'tools/verify-release-apk.sh'):
        add(name, subprocess.check_output(['git', 'show', target + ':' + name]))
    for name in ('INSTALL.txt', 'sources.csv', 'notices.csv', 'embedded-notices.txt', 'binaries.csv'):
        add(name, (here / name).read_bytes())
    for name in ('ApexRGS-app-source.tar.gz', 'LibretroDroid-patched-source.tar.gz', 'libchdr-source.tar.gz'):
        data = (p / name).read_bytes()
        assert hashlib.sha256(data).hexdigest() == report['source_snapshot_hashes'][name]
        add('sources/' + name, data)
    add('unsigned-build-provenance.json', (p / 'build-provenance.json').read_bytes())
    add('signed-native.json', (base / 'signed-native.json').read_bytes())
    with zipfile.ZipFile(apk) as signed:
        for name in sorted(signed.namelist()):
            if name.startswith('assets/licenses/') and name.endswith('.txt'):
                add(name.removeprefix('assets/'), signed.read(name))
        with (here / 'binaries.csv').open() as f:
            binary = list(csv.DictReader(f))
        assert len(binary) == 69
        for row in binary:
            assert hashlib.sha256(signed.read(row['path'])).hexdigest() == row['sha256']
    with (here / 'notices.csv').open() as f:
        notices = list(csv.DictReader(f))
    assert len(notices) == 301
    for row in notices:
        sha = row['sha256']
        path = 'references/' + sha + '.txt'
        if path not in sums:
            data = (base / 'documents' / (sha + '.txt')).read_bytes()
            assert hashlib.sha256(data).hexdigest() == sha
            add(path, data)
    add('SHA256SUMS', ''.join(f'{v}  {k}\n' for k, v in sorted(sums.items())).encode())
with zipfile.ZipFile(kit) as z:
    for name, sha in sums.items():
        assert hashlib.sha256(z.read(name)).hexdigest() == sha
print('Verified', len(sums), 'source and notice entries')
