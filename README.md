# NHSpectrum

Android 10+ radio diagnostics for authorized environments. The app starts paused. The handset supplies Wi-Fi, Bluetooth LE, cellular and GNSS readings. USB companions report their own status separately.

## Android releases

**[Download the 2.5.0-rc02 APK](https://github.com/n00rzday1-ship-it/NHSpectrum/releases/download/v2.5.0-rc02/NHSpectrum-2.5.0-rc02-debug.apk)** · [Release notes and checksum](https://github.com/n00rzday1-ship-it/NHSpectrum/releases/tag/v2.5.0-rc02) · [All releases](https://github.com/n00rzday1-ship-it/NHSpectrum/releases)

This debug-signed preview is for test devices. If Android reports a signing conflict, export your saved route before uninstalling an earlier build. Uninstalling clears local app data.

**Upcoming work** includes GPS accuracy and battery checks on physical phones, ESP32 update and recovery tests, and a review of translations and screen-reader navigation. See the [release checklist](docs/FIELD_REVIEW.md#verification-and-remaining-work) for details.

## Using the app

| View | What it shows |
| --- | --- |
| Radar | Tap a counter to filter, then tap a signal for its strength and age. Stronger readings sit closer to the center. Icons use angular spacing for readability. Only the red map-pin arrow indicates a direction. |
| Scan | Review recent readings and advertised Wi-Fi security. The Channels view keeps up to 24 Wi-Fi updates and exports aggregate frequency readings as CSV. |
| Map | Long-press to pin a destination. Follow the dashed red guide and record your phone’s path in solid red. Export a session as JSON or GeoJSON. |
| Satellites | Check which satellites the phone uses for a fix. Tap a row to follow its live measurements. North is up and the center is overhead. |
| Hardware | Review phone capabilities, USB drivers, permissions and the firmware profile. Open the field guide here. |
| Term | Connect a USB companion, run diagnostics and review a firmware update. Type `/help` for available commands. |
| Settings | Choose scan sources, battery and display options, app language, color and permissions. |

Use **Settings** to select sources. Tap **Start scan** to request the needed permissions. Android can deny, rate-limit or cache results. **Pause** clears live phone readings. Leaving the foreground also stops route recording. The USB companion has its own state. Stop the board separately before disconnecting.

**Channels** uses measured Wi-Fi RSSI and primary frequency. Brightness represents the strongest reading in a batch. Gaps carry no measurement. The app has no raw IQ input, RF noise floor, calibrated waterfall or interference measurement. Cellular RSRP and Wi-Fi RSSI measure different quantities.

### Recording a survey

1. Select sources in **Settings** and tap **Start scan** on Radar, Scan or Map. To record only your route, leave scanning paused.
2. Grant precise location on **Map**. Wait for a fresh GPS fix with reported accuracy of 25 m or better. Long-press to set a destination or use **Unpin** to clear it. The dashed line shows a direct bearing, without street routing.
3. Tap **Start wardriving**. Keep the app in the foreground. After you stop, choose **JSON** for time-stamped receiver samples or **GeoJSON** for geographic features. The [map guide](MAP_CONFIGURATION.md) explains the fields and limits.

### Checking a companion

Connect via USB OTG and open **Term**. Use `/detect` to review the inventory. Choose **Connect** for a single serial port or select one in **Hardware**. Allow Android’s USB prompt and wait for the firmware profile. A serial driver alone cannot confirm the board model.

- `/wifi` and `/ble` summarize local phone diagnostics. `/alerts` reads deauthentication and disassociation counters from compatible passive firmware. A management event by itself does not establish an attack.
- The built-in lab commands on supported firmware produce clearly labelled synthetic events. The diagnostics-only build keeps its radios off.
- `/firmware` opens the same review flow as **Firmware**. Back up your board independently first. Use only a trusted, matching WROOM-32 ZIP with `bootloader.bin`, `partitions.bin` and `firmware.bin`. After confirmation, the installer erases the affected sectors and checks the bytes written. Read the [update limits](docs/HARDWARE_PROTOCOL_V1.md) before connecting a board.

## Data and privacy

- The map records your route only after you choose **Start wardriving**. A dot marks the receiver. Counts cover observations within five seconds of the accepted GPS fix. No per-device identifiers are written to new routes.
- One saved session is kept locally. Export before clearing. Older installations can have an existing identifier-bearing session. This version omits those identifiers from JSON and GeoJSON. Clearing the session deletes the local legacy copy.
- Online maps request the viewed area from OpenStreetMap. Select cached tiles only before opening the map to avoid online tile requests. Cached coverage is incomplete.
- **Hardware → Field guide** works with built-in responses. For optional on-device explanations, import a trusted compatible text model in LiteRT-LM format and enable it for the session. No model or cloud API key ships in the APK. Generated text may be inaccurate. The guide cannot issue board commands.
- Technical exports, console output and crash reports can be sensitive. Review before sharing.

## Build and verify

Use JDK 17 and Android SDK platform 35. The wrapper selects Gradle 8.9.

```sh
./gradlew testDebugUnitTest lintDebug assembleDebug assembleRelease
./gradlew connectedDebugAndroidTest
```

The second command needs a clean English emulator. The [Android build](https://github.com/n00rzday1-ship-it/NHSpectrum/actions/workflows/build.yml) produces a test APK, an unsigned release APK and test reports. The debug APK is for installation on test devices. Production distribution requires the owner's signing key and device validation. Never commit signing credentials.

### Publishing the next preview

After a successful Android build on `main`, set `version` in [the preview notes](docs/preview.md) to the APK's new pre-release version and `build_run` to the numeric ID at the end of the build URL. Update the notes, test results and download links above. Pushing those notes to `main` runs [Publish Android preview](https://github.com/n00rzday1-ship-it/NHSpectrum/actions/workflows/preview.yml). It checks the original artifact, signature, package and version, then publishes the APK and checksum under a new tag at the build commit. Ordinary app changes do not publish a release.

### Firmware

The [firmware workflow](https://github.com/n00rzday1-ship-it/NHSpectrum/actions/workflows/firmware-wroom.yml) builds separate WROOM-32 packages for each capacity. The diagnostics variant runs with radios off. Android updates require a matching profile, supported capacity, a trusted package and explicit confirmation. No backup, full-chip erase or automatic recovery is available in the app.

## Engineering notes

- [Audit, implementation decisions and outstanding checks](docs/FIELD_REVIEW.md)
- [Runtime capabilities](docs/CAPABILITY_MATRIX.md)
- [USB protocol and update limits](docs/HARDWARE_PROTOCOL_V1.md)
- [Map behavior](MAP_CONFIGURATION.md)
