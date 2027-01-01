---
version: 0.17
build_run: 53181241048
---

### Radar counters

Wi-Fi, BLE, Cell and Drone each show the saved scan log total in large type and the live **Now** count underneath. The **Seen** row is gone from Radar. You can still review session totals in **Map → Scan log** or **Settings → Scan log**.

Tap a card to filter the plot. Tap it again to restore all radios. The numbers cover all Radar pages. When a signal expires, it leaves the live count. The saved total stays until you clear the log.

[View the Radar cards with example counts](https://github.com/n00rzday1-ship-it/NHSpectrum/blob/v0.17/docs/screens/radar-counters.png)

All 87 unit tests passed. The [Android 10 and 15 emulator checks](https://github.com/n00rzday1-ship-it/NHSpectrum/actions/runs/53181241075) passed 27 tests on each version. Android lint reported the same 31 warnings as 0.16 and zero errors. The card preview uses test data.

### Installing from 0.16

**You can keep HUNTWARE 1.1.0.** The Radar change is in the Android app.

The two GitHub test APKs have different signing certificates. Before uninstalling 0.16, export your route and counts and save any model file outside the app. Removing the app clears its private data. The count export is a record and cannot restore the saved counter values in a new installation.
