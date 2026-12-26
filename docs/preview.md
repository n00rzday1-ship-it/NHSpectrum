---
version: 0.08
build_run: 51974528558
---

**NHSpectrum V.0.08 · Created by Noorzzz**

## Cell reception with or without a SIM

- Open **Radar → CELL** or **Scan → Cell** and allow precise location. Enable cellular if you turned it off in a previous version. The app reads recent Android reports across all radios even with no active subscription. With phone permission it also requests updates for each active SIM.
- Check serving cells, neighbors and signal-only readings separately. Tap a reading to see the operator, technology, power, age and available network identifiers. Missing values stay unavailable. Signal-only readings are excluded from route and notification cell totals.
- Networks are unrestricted by carrier. Android can limit updates or return no cells, particularly with no SIM. One tower may host multiple cells. An empty result cannot establish that the area has no coverage.

## Locate a paired BLE accessory

Tap your own advertising accessory on **Radar → BLE** and choose **Locate my accessory**. A graph shows up to 20 recent readings. Beeps speed up with stronger reception and stop after three seconds without a new reading. Mute in the dialog or use **Settings → Locator** to set the preference and test media volume. The radar uses signal strength for radius. Icon angles leave space between readings. Physical direction and distance cannot be determined from these measurements.

## ESP32 event history

Open **Hardware → Deauth waterfall** with a compatible HUNTWARE passive companion. The chart groups received frames by channel and by second for one minute. Red marks deauthentication and amber marks disassociation. Brightness indicates count and blue shows peak strength. Tap to inspect a mark. The ESP32 listens to one channel at a time. The chart excludes lab simulations and cannot measure continuous SDR power or confirm an attack.

## Verification and upcoming checks

54 unit tests passed. Android lint, APK assembly and signature verification succeeded. [Android 10 and 15 emulator checks](https://github.com/n00rzday1-ship-it/NHSpectrum/actions/runs/51974528593) passed 9 tests per device. The radio panels use test fixtures in these checks.

Physical validation remains open for different phone modems with zero, one and two SIMs, BLE audio and reception, and live USB events on WROOM-32 and S3 hardware. This preview uses the existing passive firmware protocol.
