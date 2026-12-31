---
version: 0.12
build_run: 52917868092
---

### Check your existing ESP32 before updating firmware

1. Release BOOT and connect over USB. In **Term → Connect**, wait for **HUNTWARE ready** and the version. The app still recognizes the previous WROOM 1.0.0 firmware.
2. If the port opens without a version, tap **EN** once, then **Retry handshake**. On a laptop, **Check HUNTWARE** in the web flasher requests the version without starting an install.
3. Use **Firmware → Update or reinstall…** only when you intend to replace a working installation. A ROM capacity check leaves flash unchanged. Back up the board first. Confirm writing only on a compatible, unprotected classic ESP32 with 2 or 4 MiB of flash.

### Changes

- The Android USB reader now handles CH340 1a86:7523 idle timeouts separately from failed reads. The app retries identification at startup and after a missed heartbeat. The bundled WROOM 1.0.1 firmware carries its identity in periodic status messages.
- Android checks for an existing download session before automatic reset. Flash errors include the operation that failed. The app distinguishes verified writes from a running companion.
- Radar and Map show live readings and a separate **Seen** total for this app session. The totals count distinct reported identifiers, with no new location history. Cell IDs can share towers and Remote ID hints can overlap with BLE.
- The [README gallery](https://github.com/n00rzday1-ship-it/NHSpectrum#app-screenshots) includes the previous interface with GPS coordinates removed.

### Verification

The [APK build](https://github.com/n00rzday1-ship-it/NHSpectrum/actions/runs/52917868092) passed 70 unit tests. The [Android emulator checks](https://github.com/n00rzday1-ship-it/NHSpectrum/actions/runs/52917868198) passed 13 tests each on API 29 and 35. Android lint reported 0 errors and 32 warnings.

Android and web transfer tests use simulated USB peers with the actual firmware images. No physical phone-to-CH340 flash or reboot was verified. If a connection still fails, report the last stage, UI error and device model with private details removed.
