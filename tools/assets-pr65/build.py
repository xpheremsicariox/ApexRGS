"""Collect files for the signed PR 65 APK, with the exact archive and per-file hashes checked."""
import hashlib, json, os, sys, zipfile, subprocess
from pathlib import Path

base = Path(__file__).resolve().parent
target = '3c38f4678150d417c6ef3e1f6b9fc5556e63a5bb'
signed = Path("ApexRGS-1.19.2-PR65.apk")
def digest(data):
    return hashlib.sha256(data).hexdigest()

with zipfile.ZipFile('input.zip') as ci, zipfile.ZipFile('references.zip') as refs, zipfile.ZipFile('credits.zip') as credits, zipfile.ZipFile(signed) as apk:
    report = json.loads(ci.read('provenance/build-provenance.json'))
    assert report['app_revision'] == target and target.encode() in apk.read('META-INF/version-control-info.textproto')
    assert report['apk_sha256'] == digest(ci.read('ApexRGS-unsigned.apk'))
    def read(name):
        if name == 'signed-native.json':
            return Path(name).read_bytes()
        if name == 'unsigned-build-provenance.json':
            return ci.read('provenance/build-provenance.json')
        if name.startswith('sources/'):
            return ci.read('provenance/' + name.split('/', 1)[1])
        if name.startswith('licenses/'):
            return apk.read('assets/' + name)
        if name.startswith('Android/'):
            return credits.read(name.split('/', 1)[1])
        if name.startswith('references/') or name in ('binaries.csv','sources.csv','notices.csv','embedded-notices.txt'):
            return refs.read(name)
        if name == 'INSTALL.txt':
            return refs.read(name).replace(b'ApexRGS-1.19.2.apk', signed.name.encode())
        if name in ('README.md','DATA-NOTICES.md'):
            return (base / name).read_bytes()
        return subprocess.check_output(['git','show',target + ':' + name])
    with zipfile.ZipFile('ApexRGS-1.19.2-PR65-sources-and-notices.zip','w') as bundle:
        sums = {}
        for name, h in json.loads((base / 'entries.json').read_text()).items():
            data = read(name)
            assert digest(data) == h, name
            sums[name] = h
            bundle.writestr(zipfile.ZipInfo(name),data)
        bundle.writestr(zipfile.ZipInfo('SHA256SUMS'), ''.join(f'{v}  {n}\n' for n,v in sorted(sums.items())).encode())
