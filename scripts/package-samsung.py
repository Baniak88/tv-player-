#!/usr/bin/env python3
"""Build an unsigned Tizen widget; Samsung device certificates are added locally."""
from pathlib import Path
import argparse,zipfile,xml.etree.ElementTree as ET
parser=argparse.ArgumentParser();parser.add_argument('--output',default='dist/TV-Player-Samsung-2.18.1-unsigned.wgt');args=parser.parse_args()
root=Path(__file__).resolve().parents[1]/'samsung'
required=['config.xml','index.html','style.css','diagnostics.js', 'picons-en.js','core.js','catalog-worker.js','codec-worker.js','storage.js','qrcode.js','phone.js','phone-service.js','app.js','icon.png','service.png']
for name in required:
    if not (root/name).is_file(): raise SystemExit('Missing widget file: '+name)
config=ET.parse(root/'config.xml').getroot()
ns={'w':'http://www.w3.org/ns/widgets','t':'http://tizen.org/ns/widgets'}
assert config.attrib['version']=='2.18.1'
assert config.find('t:application',ns).attrib['id']=='TVPlayer09.TVPlayer'
assert config.find('t:profile',ns).attrib['name']=='tv-samsung'
assert config.find('t:service',ns).attrib['id']=='TVPlayer09.PhoneService'
# Declaring a Smart Hub preview that is never published can leave the home screen tile blank.
assert not any('use.preview' in item.attrib.get('key','') for item in config.findall('t:metadata',ns))
# The TV launcher shows a square icon and a separate one for the background service.
for name,size in (('icon.png',512),('service.png',117)):
    head=(root/name).read_bytes()[:24];assert head[:8]==b'\x89PNG\r\n\x1a\n' and int.from_bytes(head[16:20],'big')==size==int.from_bytes(head[20:24],'big'),name
output=Path(args.output);output.parent.mkdir(parents=True,exist_ok=True)
with zipfile.ZipFile(output,'w',zipfile.ZIP_DEFLATED) as package:
    for name in required: package.write(root/name,name)
with zipfile.ZipFile(output) as package:
    assert set(package.namelist())==set(required)
    assert package.testzip() is None
print(str(output)+' — UNSIGNED, requires a Samsung certificate profile for the target TV.')
