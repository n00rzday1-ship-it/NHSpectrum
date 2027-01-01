---
version: 0.15
build_run: 53170485072
---

### Before installing

The 0.14 and 0.15 GitHub test APKs have different signing certificates. Export the route from **Map** and your counts from **Scan log** before uninstalling 0.14. Save the model file in Downloads. Uninstalling removes the app’s private data. Install 0.15, grant permissions and choose the model again if you use local AI. A working HUNTWARE 1.0.1 board needs no firmware change.

### What changed

- **Radar** shows recent counts. Failed and duplicate Wi-Fi callbacks no longer erase the displayed scan. Check the Wi-Fi age above the dial. A new batch replaces the last one. Readings also expire on a timer. BLE and Remote ID hints have 12 seconds, Wi-Fi 36 and cellular 20. Battery saver extends Wi-Fi to 66 seconds and cellular to 65. Android controls actual delivery.
- **Warnings** appear in red for unusual bursts of strong advertisements, repeated names or large, repeated reception drops. A connected board can also report a deauthentication burst. These are clues. Crowds or movement can trigger them and a phone scan cannot prove jamming.
- **Hardware → Wi-Fi & BLE activity** shows two minutes of readings by signal strength. Tap a row to inspect the sample. The separate ESP32 waterfall shows management frames received on the monitored channel. Neither chart has continuous SDR data.
- **Map** groups recent signals at the green hand pin. Tap a group for its count and peak strength. The GPS fix belongs to your phone. A [solid red line](https://github.com/n00rzday1-ship-it/NHSpectrum/blob/v0.15/docs/screens/route-test.png) connects saved points. A lighter tip previews the latest short movement and stays out of distance totals.
- **Map → Scan log** and **Settings → Scan log** hold session and saved counts. Temporary labels and advertised security or status are visible for current samples. Export counts or a grouped summary with peak dBm. Both CSVs omit names, raw IDs and location. No device database is uploaded.
- **Hardware → Field guide** answers common Bluetooth, Wi-Fi and defensive security questions offline, including common spelling errors. Scan status only appears for direct requests. Known answers appear once. General questions can use the [optional local model](https://github.com/n00rzday1-ship-it/NHSpectrum#using-the-field-guide).

### Verification

[Android build](https://github.com/n00rzday1-ship-it/NHSpectrum/actions/runs/53170485072) · [Android 10 and 15 UI checks](https://github.com/n00rzday1-ship-it/NHSpectrum/actions/runs/53170485198)

All 85 unit tests passed. Android 10 and Android 15 each passed 24 UI and integration tests. Two additional Android 15 runs verified a real Qwen3 import and local answer, then the green hand pin and red route after changing tabs. Android lint reported 0 errors and 31 existing warnings. All 12 web tests passed.

The GPS checks use simulated fixes. Physical reception, false alert rates, map lag on a handset and real USB behavior still need field checks. A successful model check cannot guarantee the accuracy of every answer.
