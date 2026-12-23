# NHSpectrum

Android 10+ radio diagnostics for authorized environments. The app starts paused. The handset supplies Wi-Fi, Bluetooth LE, cellular and GNSS readings. USB companions report their own status separately.

## Android releases

**[Download the 2.5.0-rc01 APK](https://github.com/n00rzday1-ship-it/NHSpectrum/releases/download/v2.5.0-rc01/NHSpectrum-2.5.0-rc01-debug.apk)** · [Release notes and checksum](https://github.com/n00rzday1-ship-it/NHSpectrum/releases/tag/v2.5.0-rc01) · [All releases](https://github.com/n00rzday1-ship-it/NHSpectrum/releases)

This debug-signed preview is for test devices. If Android reports a signing conflict, export your saved route before uninstalling an earlier build. Uninstalling clears local app data.

**Upcoming work** includes GPS accuracy and battery checks on physical phones, ESP32 update and recovery tests, and a review of translations and screen-reader navigation. See the [release checklist](docs/FIELD_REVIEW.md#verification-and-remaining-work) for details.

## Using the app

| View | What it shows |
| --- | --- |
| Overview | Per-source status and an age plot. Angle is sample age, radius is signal strength. No bearing or range is available. |
| Scan | Recent Android results, advertised security, channel peaks and up to 24 Wi-Fi updates. Export aggregate frequency readings as CSV. |
| Map | Your receiver position, one saved route, and optional aggregate count markers. GeoJSON includes precise receiver coordinates. |
| Hardware | USB driver recognition, permission and firmware profile. A serial driver alone cannot identify a board. |
| More | Satellite measurements, console, settings and an offline field guide. |

Use **More → Settings** to select sources. Tap **Start scan** to request the needed permissions. Android can deny, rate-limit or cache results. **Pause** clears live phone readings. Leaving the foreground also stops route recording. The USB companion has its own state. Stop the board separately before disconnecting.

**Channels** uses measured Wi-Fi RSSI and primary frequency. Brightness represents the strongest reading in a batch. Gaps carry no measurement. The app has no raw IQ input, RF noise floor, calibrated waterfall or interference measurement. Cellular RSRP and Wi-Fi RSSI measure different quantities.

## Data and privacy

- The map records your route only after you choose **Record phone route**. A dot marks the receiver. Counts cover observations within five seconds of the accepted GPS fix. No per-device identifiers are written to new routes.
- One saved session is kept locally. Export before clearing. Older installations can have an existing identifier-bearing session. This version omits those identifiers from GeoJSON. Clearing the session deletes the local legacy copy.
- Online maps request the viewed area from OpenStreetMap. Select cached tiles only before opening the map to avoid online tile requests. Cached coverage is incomplete.
- **More → Field guide** works with built-in responses. For optional on-device explanations, import a trusted compatible text model in LiteRT-LM format and enable it for the session. No model or cloud API key ships in the APK. Generated text may be inaccurate. The guide cannot issue board commands.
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
