from pathlib import Path
import csv, hashlib, subprocess, xml.etree.ElementTree as ET
cache={}
def resolve(group,artifact,version,expected=None):
    name=f'{group}:{artifact}:{version}'
    if name in cache: return cache[name]
    url='https://repo.maven.apache.org/maven2/'+group.replace('.','/')+f'/{artifact}/{version}/{artifact}-{version}.pom'
    doc=subprocess.check_output(['curl','--proto','=https','--max-time','25','-fsSL','--retry','1',url])
    checksum=hashlib.sha256(doc).hexdigest()
    if expected and checksum!=expected: raise ValueError(name)
    xml=ET.fromstring(doc)
    labels=[x.findtext('{*}name') for x in xml.findall('./{*}licenses/{*}license')]
    if labels: answer=[name,' | '.join(labels),url,checksum]
    else:
        parent=xml.find('{*}parent')
        answer=resolve(*(parent.findtext('{*}'+tag) for tag in ('groupId','artifactId','version')))
    cache[name]=answer
    return answer
with open('runtime/parent-licenses.csv','w') as out:
    writer=csv.writer(out,lineterminator='\n')
    writer.writerow(['module','license_parent','license','url','parent_sha256'])
    for r in csv.DictReader(open('runtime/libraries.csv')):
        if not r['declared_license']:
            p=resolve(*r['module'].split(':'),r['pom_sha256'])
            print(r['module'],p[:2])
            writer.writerow([r['module']]+p)
