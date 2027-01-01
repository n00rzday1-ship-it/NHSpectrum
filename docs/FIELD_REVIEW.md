# Engineering review and release checklist

Baseline reviewed on 23 December 2026 — `feat/radio-subsystems-architecture-v1`, commit `2d8c65f`. This branch included route fixes, firmware, translations and JVM tests absent from the older default branch. The scope is a foreground diagnostic tool for authorized environments.

## Audit and changes

| Area | Baseline finding | Decision |
| --- | --- | --- |
| Android build | Source files split across two nearly identical directories. CI installed platform 36 for a platform 35 build and packaged only debug. | Consolidate Kotlin packages, use platform 35, build debug and unsigned release, exercise the UI on API 29 and 35. |
| App shell | Startup showed hard-coded successful checks. All permissions were requested at launch, and an ongoing notification could outlive the scan. | Show a skippable logo intro. Request permissions on demand. Remember manual pause and otherwise resume enabled phone sources when the app returns. Never restart recording automatically. |
| Radio repository | Receipt time replaced Wi-Fi and BLE observation time. Failed broadcasts reread cached data. The modem path referenced a newer timestamp method on Android 10. | Convert device timestamps, ignore stale callbacks, handle unsupported services, use API-specific timestamps, expire absent readings. |
| Metadata | Duplicate frequency mapping rounded invalid centers. Unknown security could be labelled open. Hard-coded vendors and a constant false attack flag implied a check. | Share one classifier, display missing data explicitly, remove guesses, group advertised security and ciphers. |
| Rendering | Synthetic sweep and golden-angle targets resembled directions. Fixed-pixel arches assumed missing widths and could overflow. | Use strength for radius and label the angle as icon spacing. Reserve directional guidance for the map pin. Plot measured primary peaks, validated widths and updates over time. |
| GPS and persistence | Hidden map opened at startup. Reusing a snapshot attached persistent identifiers to several locations. Saves serialized the full object on the main thread. | Defer map creation, gate stale GPS, use time-bounded counts, keep writes on a single conflated IO queue and avoid invalid one-vertex LineStrings. |
| USB | Any first serial driver could receive a command. Device detach had no explicit handler. Oversized frames could leave a valid-looking suffix. | Detect attached devices, require selection, separate serial and protocol state, reset on removal, discard oversized lines through their terminator. |
| Firmware | Capacity defaulted to a prior board, ZIP inflation was unbounded, and the ROM path used stub-style response sizing and block padding. | Read the classic chip signature and JEDEC ID twice before installation, bound decompression and verify CRC and partition layout, require confirmation, use the classic ROM SPI setup, 1 KiB blocks and four-byte status. |
| Console and guide | Console output stopped following after the line cap. No standalone assistant. | Bounded console, follow switch, built-in answers and optional device-local model. No automated actions. |

## Dependency and test review

The project keeps JDK 17, Gradle 8.9, AGP 8.7.2, Kotlin 2.2.10, Compose BOM 2024.10.01 and compile/target API 35. Kotlin sources and tests now share the same package root. The unused Google Play location library was removed. The map still depends on archived osmdroid 6.1.20. Evaluate a maintained replacement with reference screenshots before switching. USB support uses usb-serial-for-android 3.10.0 from JitPack. LiteRT-LM 0.16.1 adds native libraries to the APK. Check architecture support, file size, native page alignment and runtime memory on target devices before release.

The legacy path-loss estimator and heuristic classes remain isolated test subjects. The interface does not use them to claim range or an attack. Public Wi-Fi requests still use Android's deprecated, throttled scan request API. Android and vendor policy control delivery. A successful request alone cannot establish a fresh result.

## Android 0.17 Radar cards

- Compare the large number on each card with the Log column in Scan log. Check that Now counts all pages even when a card is selected. For Cell, compare Now with serving links only.
- Pause scanning. All four cards should show Now 0 and keep their saved totals. Check that Seen appears only inside Scan log. Resume and verify that recent signals return.
- Try a narrow screen and a larger system font. Check that two rows of cards remain readable when four cards no longer fit on one row.

## Android 0.16 and HUNTWARE 1.1.0

- The host C++ checks use synthetic integer observations. Compile both board capacities and verify partition bounds. Check that the standalone archives match all six files embedded in the HTML.
- In Android, check the mixed-security fixture, malformed USB messages, repeated sequence numbers, phase changes, stop/clear and stale snapshots. Confirm that a matching warning has one source label and the chart keeps both receiver counts.
- Before field qualification, check the BLE controller allocation and sustained heap on physical 2 and 4 MiB boards. Check idle, Start, Stop, unplug and restart in each phase. Inspect time intervals, drop counters and USB reconnects with a known ordinary access point and a personal accessory. The emulators cannot measure detection sensitivity or false positive rates.
- Check the hosted and downloaded installer in white and black, on desktop and mobile, including saved theme choice and a non-writing version check. Bench validation of flashing and radio reception remains pending.

## Android 0.15

- The Radar display window is independent of measurement acceptance, GPS pairing and audio expiry. Test delayed broadcasts, a repeated Android result, a fresh smaller batch, a valid empty sweep and a screen-off interval. A pause must clear the visible data and all active warnings. Saved counts survive a pause.
- Phone activity uses separate Wi-Fi batches and eight-second BLE windows, capped at 512 unpaired addresses per BLE window. The in-memory chart holds 120 seconds of grouped counts. It excludes unknown or masked addresses. Keep an eye on legitimate repeated names in mesh networks and crowded venues. Verify that a repeated address contributes only once per window.
- A red notice can indicate at least 12 IDs with one strong name, 15 distinct strong names close to the peak or 32 tightly grouped strong signals. Two consecutive measured declines in both count and peak level relative to three earlier samples can flag interference. No samples means no new evidence. A connected companion contributes a separate Radar warning at five received deauth frames across the latest three one-second bins. These thresholds need field calibration. They cannot prove intent.
- Confirm that the temporary log labels change when the dialog closes. Compare counts and the grouped security CSV with the same local sample. Verify that no raw names, IDs or GPS coordinates enter either CSV.
- Check a stationary phone, short walk, interrupted GPS and tab change. Distinguish the translucent tip from the solid saved line. Compare recorded distance and line delay on actual handsets. Changing the requested GPS interval cannot guarantee a higher fix rate.
- Ask the two Bluetooth spelling variants, the Wi-Fi full-form and stability questions and a defensive security question. Enable the local model, check known questions still return one answer, then ask an unrelated question. Evaluate fluency and correctness separately on real phones.

## Android 0.14

- Keep scan results separate from session totals. Replay a batch with a missing access point and let the clock advance without more callbacks. Confirm that the UI removes expired rows and keeps the distinct counts. Repeat across pause and resume. On a physical phone, check how long Android leaves gaps between scans.
- Begin a route with an accurate fix, move, change tabs and return. Verify the hand tip stays aligned while panning and zooming. Verify the red trace starts at the first fix. Distinguish the dashed destination guide from the solid recorded line. Test lost fixes, poor accuracy and stationary drift.
- Check the guide while offline. Ask “What is AI?” and “APK എന്താണ്?”. Change tabs and rotate. Check that a rejected download leaves the installed model intact. Switch AI off, restart the app and confirm the saved setting.
- Compare **Burst view** and **Channels** using the same minute of events. Repeat the handshake, then restart the board. A new boot should reset old events. Terminal history and the chart have separate lifetimes.
- Two extra Android 15 emulator checks are opt-in on pushes that trigger the UI workflow. Include `[model-check]` in the commit message to import the hash-pinned 347 MB Qwen3 model, reject an invalid replacement and test local inference. Include `[route-check]` to use synthetic GPS fixes on a disposable emulator and check the rendered pin and line. The model and test input files are excluded from the APK.

## Android 0.13

The original in-app installer is retired. The website handles updates. The APK contains no installation packages. For this version verify Android links, USB diagnostics, repeated scans, log clearing and counts-only export independently of the desktop installation. Historical ROM fixture tests exercise previously used framing with a simulated peer.

## Verification and remaining work

Use the build, firmware and emulator workflow results for the exact revision being evaluated. Compiling a target cannot establish physical compatibility. Do not distribute an unsigned build as a production release.

1. Check denied permissions and Bluetooth, Wi-Fi, location and SIM changes on physical Android 10 and Android 15 or later phones. Compare sample timestamps with controlled inputs. Check lifecycle transitions and an extended battery and memory run.
2. Compare GNSS fixes and the rendered route against independent reference points. Check coarse-only permission, tunnels, disabled GPS, a corrupted cache and airplane mode. A missing tile must not be mistaken for a bad GPS fix.
3. On expendable backed-up test boards verify the USB bridge, actual flash capacity, boot profile and uploaded package independently. Check denial, detach, multiple devices and reconnect. Validate an entire update and reboot before approving any field install. Keep a known-good independent recovery method available.
4. Evaluate optional inference on a compatible phone with an approved model. Check memory pressure, invalid files, cancellation and whether answers remain grounded. Device storage limits and model compatibility vary.
5. Review locales, accessibility, release signing and owner-controlled distribution. Core settings and the field disclaimer are translated in eight locales. Technical views and the console still use English. A complete translation and screen-reader audit is pending.

## Boundaries

There is one local route, no multi-session database. Long sessions still incur full snapshot serialization, and abrupt process death can lose pending writes. The map relies on cached tiles when offline. Satellite imagery, calibrated RF samples, USB Wi-Fi/SDR drivers, firmware authenticity verification, Android flash backup and recovery are absent. Do not infer those capabilities from a connected device name or a successful CI build.

### Historical V.0.09 phone and companion checks

- On a dual-SIM handset, confirm the SIM labels and technology for BSNL and Airtel. Change the default data SIM and check for stale labels. Repeat with a single SIM, without a SIM, with phone permission denied and with location off. Treat missing observations as unavailable. Check that signal-only rows are excluded from route samples.
- In Radar, tap a paired BLE reading and open Signal beep. Check the graph while walking toward and away from your own accessory. Test media volume, mute from either switch, recreation, stale readings and stopping. A power change alone cannot establish physical range.
- On a spare, backed-up ESP32 with no HUNTWARE handshake, try Detect ESP32 through a CH340. Test both reset modes, invalid IDs, unsupported boards, unplugging before confirmation and both bundled sizes. Confirm the written image boots and reports its new profile.
- On a compatible passive ESP32, compare event rows with USB timestamps and the indicated channel. Verify separate counts and peak strength, queue drops, 60-second expiry, stop, unplug and reconnect. Check that simulated events and cumulative counters never create chart marks.

### Regression checks

- Cold launch with the animation switch on and off. Check Android animation scale and tap to skip. Verify notification permission grant and denial, changing totals and cleanup on pause or background.
- Pair a personal accessory in Android, check saved versus advertising entries, then disable Bluetooth and enable it again. Confirm readings disappear on power loss. Test a Classic-only headset separately.
- Select an advertising paired BLE accessory and turn on the cue. Test mute, expired samples, a tab switch, unpairing and returning from the background. Repeat with an unpaired BLE advertisement, a Wi-Fi result, a cell reading and a Remote ID hint. Check that the sound follows the selected reading and stops on expiry.
- Compare the channel chart with your own router settings. Check a missing center frequency, two overlapping widths and band changes. The chart outlines reported widths only.
- Test current location after a drag, a denied permission and a disabled provider. Check that a stale fix cannot move the camera. Verify that leaving the foreground ends recording even when automatic scanning resumes.

## References

- [Android Bluetooth pairing and discovery](https://developer.android.com/develop/connectivity/bluetooth/find-bluetooth-devices) and [BLE advertisement settings](https://developer.android.com/reference/android/bluetooth/le/ScanSettings.Builder)

- [Android Wi-Fi result semantics](https://developer.android.com/develop/connectivity/wifi/wifi-scan), [result timestamps](https://developer.android.com/reference/android/net/wifi/ScanResult) and [cell information timestamps](https://developer.android.com/reference/android/telephony/CellInfo)
- [Android cell reports](https://developer.android.com/reference/android/telephony/TelephonyManager#getAllCellInfo()) and [signal strength](https://developer.android.com/reference/android/telephony/SignalStrength)
- [Android USB host lifecycle](https://developer.android.com/develop/connectivity/usb/host)
- [Classic ESP32 serial protocol](https://docs.espressif.com/projects/esptool/en/latest/esp32/advanced-topics/serial-protocol.html), [firmware image structure](https://docs.espressif.com/projects/esptool/en/latest/esp32/advanced-topics/firmware-image-format.html) and [partition tables](https://docs.espressif.com/projects/esp-idf/en/stable/esp32/api-guides/partition-tables.html)
- [LiteRT-LM Kotlin API](https://github.com/google-ai-edge/LiteRT-LM/blob/v0.16.1/docs/api/kotlin/getting_started.md)
