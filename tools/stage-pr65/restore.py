import base64, hashlib, io, json, pathlib, zipfile, zlib
from pathlib import Path
def digest(data):
    return base64.b64encode(hashlib.sha256(data).digest())
decode = base64.b64decode
meta = json.loads(zlib.decompress(decode(Path('payload').read_text())))
a, b, c, d = map(decode, meta['blocks'])
src = Path('candidate/ApexRGS-unsigned.apk').read_bytes()
assert hashlib.sha256(src).hexdigest() == '871842bdb38e5e22d2b2bf30c9b21dc022f0282806ad92a52d1c8d53f05a1658'
# Reuse the existing APK data, ZIP directory and file digests to unpack the offline signing delta.
sep = b'\r\n\r\n'
mf = [decode(meta['mf'])]
sf = [decode(meta['sf'])]
with zipfile.ZipFile(io.BytesIO(src)) as apk:
    for i, name in enumerate(sorted(apk.namelist()), 1):
        if str(i) in meta['overrides']:
            left, right = map(decode, meta['overrides'][str(i)])
        else:
            prefix = b'Name: ' + name.encode() + b'\r\nSHA-256-Digest: '
            left = prefix + digest(apk.read(name))
            right = prefix + digest(left + sep)
        mf.append(left)
        sf.append(right)
def deflate(lines):
    return zlib.compress(sep.join(lines) + sep, 9)[2:-4]
result = src[:182006996] + a + deflate(sf) + b + deflate(mf) + c + src[182006996:-22] + d
assert hashlib.sha256(result).hexdigest() == '8b13480efe84bd4512ec0665b2776a162e4c33a87854ef823ee51fc287401e15'
Path('out/ApexRGS-1.19.2-PR65.apk').write_bytes(result)
