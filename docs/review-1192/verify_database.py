"""Use the 24 upstream data files to compare the complete ordered metadata against the app database."""
import csv, hashlib, io, json, msgpack, sqlite3, subprocess, urllib.parse, concurrent.futures, sys, collections
from pathlib import Path
base = Path(__file__).resolve().parent
ref = 'd9d504ef71d8205b0d9bda7beed9326537180094'
db = sqlite3.connect('file:' + str(Path(sys.argv[1]).resolve()) + '?mode=ro&immutable=1',uri=True)
def get(entry):
    system=entry['system']
    path=entry['filename'].split('/',1)[1]
    url='https://raw.githubusercontent.com/libretro/libretro-database/'+ref+'/'+urllib.parse.quote(path)
    data=subprocess.check_output(['curl','--proto','=https','-fsSL','--max-time','60','--retry','2','--max-filesize','30000000',url])
    assert data.startswith(b'RARCHDB')
    unpacker=msgpack.Unpacker(io.BytesIO(data[16:]), raw=False,strict_map_key=False)
    rows=[]
    for game in unpacker:
        if game is None:break
        if not game.get('name'): continue
        serial=game.get('serial')
        if isinstance(serial,bytes):serial=serial.decode('utf-8')
        crc=game.get('crc')
        if isinstance(crc,bytes):crc=crc.hex().upper()
        rows.append((game['name'],system,game.get('rom_name'),game.get('developer'),crc,serial))
    return system,path,hashlib.sha256(data).hexdigest(),rows

seen=set()
result=[]
with concurrent.futures.ThreadPoolExecutor(4) as pool:
    for system,path,sha,rows in pool.map(get,json.loads((base/'rdb.json').read_text())):
        actual=db.execute('SELECT name,system,romName,developer,crc32,serial FROM games WHERE system=? ORDER BY id',(system,)).fetchall()
        selected=[]
        for row in rows:
            if system in ('fbneo','mame2003plus') and row[4] in seen:continue
            selected.append(row)
            seen.add(row[4])
        missing=collections.Counter(actual)-collections.Counter(selected)
        extra=collections.Counter(selected)-collections.Counter(actual)
        print(system,len(selected),len(actual),len(missing),len(extra),actual==selected,flush=True)
        if missing:print('missing',next(iter(missing)))
        if extra:print('extra',next(iter(extra)))
        result.append([system,path,sha,len(actual),len(selected),sum(missing.values()),sum(extra.values()),actual==selected])
with open('database-comparison.csv','w') as out:
    writer=csv.writer(out,lineterminator='\n')
    writer.writerow(['system','rdb_path','rdb_sha256','app_rows','candidate_rows','unmatched_app_rows','extra_candidate_rows','ordered_match'])
    writer.writerows(result)
assert len(result) == 24 and all(r[-1] for r in result) and sum(r[3] for r in result) == 104073
