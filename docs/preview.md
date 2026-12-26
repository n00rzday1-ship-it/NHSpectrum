---
version: 0.07
build_run: 51916876314
---

**NHSpectrum V.0.07 · Created by Noorzzz**  
Android 10 and later. Android version code 13 follows the earlier 2.5.0 previews.

## Getting started

Allow precise location and Nearby devices for the enabled sources. Accept notifications for live counts in the notification shade. Scanning resumes when you return to the app. Pause stays in effect until you resume. Recording always requires an explicit start.

## Changes

- The new intro animates the supplied NH emblem, red scan line and capability log. Tap to skip. Choose System, Hack Mono or Serif and one of four accent colors in Settings.
- Radar has a smooth outer circle and a tappable Wi-Fi spectrum preview. Tap an icon and open its details. The chart shows measured peaks and reported widths in the selected band. The history includes up to 24 updates.
- Scan → Bluetooth separates paired accessories from live BLE readings. Find accessories opens Android discovery. Select a paired BLE accessory on Radar and enable beeps to hear changes in signal strength. The sound stops after three seconds without a fresh reading.
- Remote ID reports compatible BLE frame categories, including message packs. Hints are unverified. Wi-Fi Remote ID is unsupported. RSSI cannot establish the position or direction of a transmitter.
- Hold the map to set a destination or use Pin center. The crosshair returns to your current location. The dashed red line points directly to your pin. The solid red line follows your recorded route. Stop recording to export JSON or GeoJSON. Both include your phone coordinates and omit individual device identifiers.
- Tap a dot in Satellites for receiver details. Check constellation totals, multi-frequency readings and the rings showing which satellites contribute to a fix.
- HUNTWARE adds session history, arrow keys and local diagnostic commands. Type `/help` for the command list. The console has no access to a system shell.

## Verification

[Android build](https://github.com/n00rzday1-ship-it/NHSpectrum/actions/runs/51916876314) · [Android 10 and 15 emulator checks](https://github.com/n00rzday1-ship-it/NHSpectrum/actions/runs/51916876273)

All 42 unit tests passed. Android lint and APK signature verification passed. Five app tests passed on each emulator, covering navigation, Bluetooth diagnostics, font changes, command history, map gestures, and survey export. Live radio reception, audio, GPS accuracy and board flashing still require physical hardware.

## Upcoming

Physical phone checks for Bluetooth interoperability, notification behavior, GNSS accuracy and battery life. ESP32 recovery testing and production signing remain open.
