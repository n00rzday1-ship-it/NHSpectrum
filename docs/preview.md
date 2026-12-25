---
version: 2.5.0-rc02
build_run: 51814283669
---

Requires **Android 10 or newer**. The seven tabs are back. Choose sources in **Settings** and tap **Start scan** to request permissions. The phone works without an ESP32.

## What changed

- **Radar** brings back the circular sweep, four counters and teal theme. Tap a counter to filter readings or a signal icon to inspect it. The Bluetooth icon changes when a device advertises a recognized service. Drone icons indicate unconfirmed Remote ID hints.
- **Map** now reuses route and sample overlays. Long-press to pin a destination. The dashed red line shows the direct path to the pin and the solid line follows your recorded route. A separate red arrow on Radar points toward the pin when GPS and the compass are usable. Individual radio angles are for readability. Signal strength cannot determine left or right.
- **Survey export** supports JSON and GeoJSON. Start scanning before recording to include fresh signal counts. JSON includes available peak strengths. Stop recording to export. Both formats contain precise phone coordinates and omit individual radio identifiers.
- **Satellites** refreshes open details and favors signals used in the fix when the receiver reports multiple bands for one satellite.
- **Hardware** replaces OPS. In **Term**, type `/help` to see USB, firmware and diagnostic commands. Passive event counts require compatible firmware. Android updates are limited to recognized ESP32-WROOM-32 profiles reporting 2 or 4 MiB. Only image sectors are erased.
- **Settings** includes reduced motion and translated scan, map and privacy controls. Some technical screens remain in English.

## Verification

The [Android build](https://github.com/n00rzday1-ship-it/NHSpectrum/actions/runs/51814283669) passed all 37 unit tests, Android lint and APK signature verification. Three [app tests](https://github.com/n00rzday1-ship-it/NHSpectrum/actions/runs/51814283671) passed on each of the Android 10 and Android 15 emulators. They cover navigation, activity recreation, firmware controls without a connected board, offline map behavior and route exports. Physical radio reception, GNSS accuracy and USB flashing remain unverified.

## Upcoming

Physical phone checks for battery life, GNSS, compass alignment and dense radio environments. ESP32 update and recovery tests on spare hardware. Screen-reader, translation and production-signing review.
