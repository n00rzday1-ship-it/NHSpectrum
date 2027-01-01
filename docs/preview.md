---
version: 0.16
build_run: 53178709787
---

### Get started

1. Back up your saved route, export counts and keep the original model file outside app storage. The 0.15 and 0.16 test certificates differ. Android requires removing the older test app before installing this APK.
2. For board activity, back up your ESP32 and install **HUNTWARE 1.1.0** with the desktop web flasher. It selects the package for a compatible classic 2 or 4 MiB board. After restart, choose **Check HUNTWARE** with BOOT released.
3. Start phone scanning, connect the board in **Term**, then choose **Hardware → Deauth waterfall → Start passive monitor**. Open **Wi-Fi & BLE activity** for both receivers. The board and phone have separate stop controls.

### What changed

- Radar now shows red warnings for possible Wi-Fi or BLE spam, repeated reception drops and possible evil twins. If both sources see the same pattern within 12 seconds, one alert shows **Phone + ESP32**. Their counts stay separate.
- The activity waterfall shows the latest signal-strength distribution above a two-minute history. A red edge marks an alert. Tap a row to inspect its time, source, count and peak strength. [View a labelled emulator example](https://github.com/n00rzday1-ship-it/NHSpectrum/blob/main/docs/screens/activity-test.png).
- HUNTWARE alternates six seconds on the selected Wi-Fi channel with three seconds of passive BLE listening. Wi-Fi management events during BLE listening can be missed. Board BLE reports are aggregate only.
- The flasher uses white and black themes with red accents from the NH logo. It remembers the theme selected in your browser.

### Interpreting alerts

An open and a protected Wi-Fi network sharing a visible name can indicate a lookalike or an intentional guest network. Two sustained declines in both count and peak strength can indicate interference. Movement, crowds, obstructions or changing addresses can cause similar patterns. Silence alone never triggers a jamming alert. The chart displays counts by received strength. These observations cannot establish intent or identify a jammer.

### Verification

The Android build passed 87 unit tests. Android 10 and 15 emulators each passed 26 tests. The extra GPS route and local model checks also passed on Android 15. Lint reported 0 errors and 31 warnings. The C++ detector tests and both WROOM capacity builds passed. All 13 flasher tests passed using simulated devices. Chrome verified both themes at 10 screen widths.

[Emulator reports](https://github.com/n00rzday1-ship-it/NHSpectrum/actions/runs/53178709829) · [Firmware and Chrome checks](https://github.com/n00rzday1-ship-it/NHSpectrum/actions/runs/53179245122)

Physical USB flashing, boot, real-world reception, detection accuracy and false-positive rates still need validation on hardware. This is a debug-signed test build.
