---
version: 0.14
build_run: 53127640832
---

### Before installing

Keep a working HUNTWARE 1.0.1 board on its current firmware. The GitHub 0.13 and 0.14 APKs have different debug certificates. Export the route from **Map** and the counts from **Scan log** before uninstalling 0.13. Install 0.14 and grant permissions again. Keep your original AI model file in Downloads. Uninstalling removes the app’s private copy.

### What changed

- **Radar** shows fresh observations. Each successful Wi-Fi batch replaces the last one. Readings expire after 12 seconds for Wi-Fi, 6 for Bluetooth LE and Remote ID hints and 20 for cellular. Android can leave gaps between updates. The **Seen** and **Log** counters survive expiry.
- **Map** restores the green hand pin. The **Here** strip follows your phone with live counts. Tap a group to check its source. Your own paired BLE accessories can show a strength trend. No transmitter locations are inferred.
- **Start wardriving** saves a fresh phone fix with reported accuracy of 25 m or better. After you move a few metres, the next accepted fix draws a solid red line with a white border. Stay in the app. You can change tabs. The dashed line still guides you to a manual destination. [View a simulated route](https://github.com/n00rzday1-ship-it/NHSpectrum/blob/v0.14/docs/screens/route-test.png).
- **Hardware → Field guide** answers more questions offline, including “What is AI?” and “APK എന്താണ്?”. For general questions choose **AI model → Download Qwen3**, return and **Choose model**. Wait for the test reply. The saved copy and switch survive tab changes and restarts. Opening a blocked download no longer replaces a working model. [Setup and limitations](https://github.com/n00rzday1-ship-it/NHSpectrum#using-the-field-guide).
- **Hardware → Deauth waterfall** adds a packet-rate plot and coloured bursts. Tap a row for both counts, or choose **Channels** for channel and peak signal. The chart uses received management frames. Continuous radio power requires different hardware. [See the emulator test](https://github.com/n00rzday1-ship-it/NHSpectrum/blob/v0.14/docs/screens/waterfall-test.png).

### Checks

The [Android build](https://github.com/n00rzday1-ship-it/NHSpectrum/actions/runs/53127640832) passed 78 unit tests. Android lint reported 0 errors and 31 warnings, including dependency updates and unused resources. The [emulator run](https://github.com/n00rzday1-ship-it/NHSpectrum/actions/runs/53127640826) passed 23 tests each on Android 10 and 15. Two extra Android 15 checks passed. One verified the visible green pin, solid red route and Stop button after changing tabs with simulated GPS. The other loaded the Qwen3 model, checked the saved preference, rejected an access-error file and answered a simple question locally. All 12 web checks passed with simulated USB where required.

These tests cannot establish GPS performance on your handset, physical USB reliability, real-world radio range or AI answer quality.
