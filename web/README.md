# NHSpectrum ESP32 flasher

The desktop flasher includes both HUNTWARE packages. Android opens the flasher URL. The static site is self-contained. It sends no serial data to a server. Firmware is bundled with each release. No firmware downloads occur while writing.

## Check an existing installation

Choose **Check HUNTWARE** with BOOT released. The page opens the selected port at 115200 baud and requests the running version. It accepts a protocol v1 WROOM identity in the hello reply or a new status message, then releases the port. It does not enter download mode, write flash or log arbitrary serial data. A timeout leaves the installed firmware unconfirmed. Tap EN once and retry before considering a reinstall.

## Build from the repository root

Use Python 3.12 with PlatformIO, g++ with UBSan, Node 24 and npm. The bundle script runs the host detector checks before compiling both images.

```sh
python tools/bundle_companion.py
bash tools/build_web_assets.sh
node --test web/test/device.test.cjs
node web/export.mjs docs/index.html
mkdir -p dist
cp web/public/* web-assets/* dist/
python -m http.server --bind 127.0.0.1 --directory dist 8080
```

Open the local page in desktop Chrome or Edge or deploy the contents of `dist` over HTTPS with serial access enabled. For an offline install, keep all files together and open `index.html`. The web installer accepts only its bundled packages. On a phone without Web Serial, use **Copy flasher link** and open it on your computer.

## Single-file build

The export command embeds the same code, artwork, licenses and two firmware packages into `docs/index.html`. Open the downloaded file in desktop Chrome or Edge. The file makes no external requests to load the installer. To publish with GitHub Pages, use the `main` branch and `/docs`, with the included `.nojekyll` marker. Regenerate the file with the exact Web Assets artifact from the approved Android build before publishing a new version.

## Appearance

The flasher follows the system appearance on first use. Choose the sun or moon in the header to store a white or black background locally. Red follows the NH mark and green indicates a successful check. The Chrome test in `web/test/layout.cjs` covers the exported page at ten widths, reloads the saved preference and checks a simulated HUNTWARE link.

| White | Black |
| --- | --- |
| [![White theme](../docs/screens/flasher-white.png)](../docs/screens/flasher-white.png) | [![Black theme](../docs/screens/flasher-black.png)](../docs/screens/flasher-black.png) |

## Verification

The release workflow creates separate 2 MiB and 4 MiB downloads from the same verified package, checks all six binary hashes and confirms the APK excludes both firmware ZIPs, runs the production Espressif compression and MD5 verification path against simulated flash, and checks that bad packages, protected devices, disconnection and changed IDs block installation. A hash checks file integrity. It cannot establish who authored the firmware.

To qualify a physical release, use a backed-up classic development board and a stable USB connection. Check automatic and manual boot, cancellation without writing, detection without an existing companion, successful sector writes, checksum verification and the HUNTWARE hello after reboot. Test unplugging during review separately. Never intentionally remove power during a write.
