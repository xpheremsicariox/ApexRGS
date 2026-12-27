"""Generate deterministic per-system name indexes from the pinned recursive GitHub tree.
Usage: python3 tools/index-cheats.py path/to/tree.json
The input is https://api.github.com/repos/libretro/libretro-database/git/trees/<sha>?recursive=1
"""
import gzip
import json
import re
import sys
from pathlib import Path

root = Path(__file__).resolve().parents[1] / 'apex-app/src/main'
source = next((root / 'java').rglob('CheatBrowser.kt')).read_text()
revision = re.search(r'REVISION = "([a-f0-9]{40})"', source)[1]
tree = json.loads(Path(sys.argv[1]).read_text())
if tree['truncated'] or tree['sha'] != revision:
    raise ValueError('Use a complete tree at the revision pinned in CheatBrowser.kt')
output = root / 'assets/cheats'
output.mkdir(exist_ok=True)
for system, folder in re.findall(r'"(\w+)" to "([^"]+)"', source.split('private val tags')[0]):
    prefix = 'cht/' + folder + '/'
    names = sorted(item['path'][len(prefix):-4] for item in tree['tree']
                   if item['path'].startswith(prefix) and item['path'].endswith('.cht'))
    if not names or any('/' in n or '\n' in n for n in names):
        raise ValueError(folder)
    print(system, len(names))
    (output / (system + '.idx')).write_bytes(gzip.compress('\n'.join(names).encode(), mtime=0))
