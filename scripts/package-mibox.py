#!/usr/bin/env python3
"""Make an offline installer bundle for the separate Xiaomi Mi Box S build (pl.tvplayer.mibox)."""
import argparse
import hashlib
from pathlib import Path
import zipfile

root = Path(__file__).resolve().parents[1]
parser = argparse.ArgumentParser(description=__doc__)
parser.add_argument('--apk', type=Path, default=root / 'mibox/build/outputs/apk/debug/mibox-debug.apk')
parser.add_argument('--output', type=Path, default=root / 'dist/OKTV-MiBox.zip')
args = parser.parse_args()
apk = args.apk.read_bytes()
with zipfile.ZipFile(args.apk) as archive:
    if not {'AndroidManifest.xml', 'classes.dex'} <= set(archive.namelist()):
        raise SystemExit('Input is not an Android application APK')
args.output.parent.mkdir(parents=True, exist_ok=True)
with zipfile.ZipFile(args.output, 'w', compression=zipfile.ZIP_DEFLATED) as archive:
    archive.writestr('OKTV-Player-MiBox.apk', apk)
    archive.writestr('SHA256SUMS', hashlib.sha256(apk).hexdigest() + '  OKTV-Player-MiBox.apk\n')
    archive.writestr('install-mibox.sh', (root / 'scripts/install-mibox.sh').read_bytes())
    archive.writestr('CZYTAJ-MIBOX.md', (root / 'MIBOX.md').read_bytes())
print(args.output)
