#!/usr/bin/env bash
set -euo pipefail
mkdir -p web-assets
python - <<'IMAGES'
from pathlib import Path
import base64, hashlib, json, zipfile
images = {}
for size in (2, 4):
    with zipfile.ZipFile(f'build/desktop-packages/huntware-{size}.zip') as archive:
        images[size] = {}
        for file in ('bootloader.bin', 'partitions.bin', 'firmware.bin'):
            raw = archive.read(file)
            images[size][file] = dict(data=base64.b64encode(raw).decode(), sha256=hashlib.sha256(raw).hexdigest())
Path('web-assets/firmware.js').write_text('window.HUNTWARE='+json.dumps(images, separators=(',',':'))+';')
IMAGES
work=$(mktemp -d)
trap 'rm -rf "$work"' EXIT
out="$PWD/web-assets"
cp tools/serial/package*.json "$work/"
cd "$work"
npm ci --ignore-scripts --no-audit --no-fund
echo 'export {ESPLoader,Transport} from "@espressif/esptool-js";' > serial-entry.js
node_modules/.bin/esbuild serial-entry.js --bundle --format=iife --global-name=Espressif --platform=browser --target=chrome100 --outfile="$out/serial.js" --minify
find node_modules -type f -iname 'license*' -exec sh -c 'for f; do echo "$f"; cat "$f"; echo; done' sh {} + > "$out/THIRD_PARTY.txt"
test -s "$out/THIRD_PARTY.txt"
