---
version: 0.13
build_run: 53094312877
---

### Keep your working HUNTWARE 1.0.1

If **Term** already says **HUNTWARE ready**, you can keep the installed firmware. Updating the APK alone requires no board changes. **Term → Firmware**, `/firmware` and **Hardware → Open web flasher** open the same website. Use **Copy link** to move to desktop Chrome or Edge, with the board connected to the computer. The Android installer and its two firmware archives have been removed.

### What changed

- **Hardware → Deauth waterfall** shows received packet counts over 60 seconds, per-channel peak signal, recent red deauth activity and the peak count per second. Amber shows disassociation. Tap a mark for details. These are reported events. Continuous RF power is unavailable.
- **Term** folds repeated identical status reports. A stopped monitor can report that the radio is not ready before first use.
- **Radar** uses display names and advertised services for icons including TVs, headsets, watches, vehicles and mesh. Tap to see the underlying radio. The icons are hints.
- **Map** shows the receiver as a blue dot and groups nearby live readings by icon next to the GPS information. No transmitter coordinates are inferred.
- **Scan log** in Radar, Map and Settings exports counts as CSV or pauses scans and clears the log. **Now** is live. **Seen** counts distinct IDs in the session. The large log total adds sessions until cleared. The same device may count again on a new launch or a changed ID. Only counters and limit flags persist. The CSV excludes coordinates and device identifiers. Use **Clear route** separately for recorded paths.
- **Hardware → Field guide** includes a Waterfall topic and a [setup guide for optional on-device AI](https://github.com/n00rzday1-ship-it/NHSpectrum#using-the-field-guide).

### Verification

The [APK build](https://github.com/n00rzday1-ship-it/NHSpectrum/actions/runs/53094312877) passed 72 unit tests. The [emulator suite](https://github.com/n00rzday1-ship-it/NHSpectrum/actions/runs/53094312952) passed 19 tests each on Android 10 and 15. Android lint reported 0 errors and 33 warnings, including dependency updates and unused resources. All 12 web checks passed with simulated USB where required.

[View the waterfall test screenshot](https://github.com/n00rzday1-ship-it/NHSpectrum/blob/main/docs/screens/waterfall-test.png)

Physical USB operation, real-world packet counts and optional model inference still need a compatible phone and board. The emulator chart fixture uses labelled test data. No demo readings are injected into the app.
