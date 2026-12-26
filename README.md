# NHSpectrum

Android 10+ radio diagnostics for authorized environments. Scanning runs while the app is visible, once you grant access. The handset supplies Wi-Fi, Bluetooth LE, cellular and GNSS readings. USB companions report their own status separately.

## Android releases

**[Download NHSpectrum V.0.07](https://github.com/n00rzday1-ship-it/NHSpectrum/releases/download/v0.07/NHSpectrum-0.07-debug.apk)** · [Release notes and checksum](https://github.com/n00rzday1-ship-it/NHSpectrum/releases/tag/v0.07) · [All releases](https://github.com/n00rzday1-ship-it/NHSpectrum/releases)

This debug-signed preview is for test devices. If Android reports a signing conflict, export your saved route before uninstalling an earlier build. Uninstalling clears local app data.

**Upcoming work** includes GPS accuracy and battery checks on physical phones, ESP32 update and recovery tests, and a review of translations and screen-reader navigation. See the [release checklist](docs/FIELD_REVIEW.md#verification-and-remaining-work) for details.

## Using the app

| View | What it shows |
| --- | --- |
| Radar | Tap a counter to filter, then tap a signal for its strength and age. Stronger readings sit closer to the center. Icons use angular spacing for readability. Only the red map-pin arrow indicates a direction. |
| Scan | Review recent readings and advertised Wi-Fi security. Tap **Wi-Fi spectrum** for channel widths, peak readings and 24 updates of history. Export channel peaks as CSV. |
| Map | Tap the crosshair to follow your location. Long-press the map or use **Pin center** to set a destination. Follow the dashed red guide and record your phone’s path in solid red. Export a session as JSON or GeoJSON. |
| Satellites | Check which satellites the phone uses for a fix. Tap a plotted dot or row for live measurements. A ring marks use in the fix. North is up and the center is overhead. |
| Hardware | Review phone capabilities, USB drivers, permissions and the firmware profile. Open the field guide here. |
| Term | Connect a USB companion, run diagnostics and review a firmware update. Type `/help` for available commands. |
| Settings | Choose scan sources, battery saver, launch animation, language, accent and font. |

Choose sources under **Settings**. Use **Allow access** to grant precise location and the permissions needed by enabled sources. Android can deny or rate-limit results. If another source needs permission, check **Scan → Allow access**. **Pause** clears live readings and stays in effect across restarts. **Resume** restores automatic foreground scanning. Leaving the app stops scanning and ends route recording. Returning never starts a recording. Stop a connected USB board separately.

Allow notifications to keep an eye on Wi-Fi, BLE, cell and Remote ID totals in the notification shade. NHSpectrum removes the RF monitor when you pause scanning or leave the foreground. Remote ID hints are a subset of BLE. The status icon and notification visibility depend on your phone’s system settings.

**Launch animation** controls the skippable logo intro. Android’s animation setting also controls radar motion. **Settings → Interface font** offers System, Hack Mono and Serif. The HUNTWARE prompt always uses monospace.

### Bluetooth and sound

1. Open **Scan → Bluetooth**. The first list shows accessories already paired in Android. **Find accessories** opens the system Bluetooth screen for discovery and pairing. A saved pairing alone cannot confirm presence.
2. Check **BLE advertisements** for live readings. Some accessories use only Classic Bluetooth or stop advertising when connected. If the list is empty, check Bluetooth, device location, Nearby devices permission and the Bluetooth switch in NHSpectrum.
3. Select your own paired BLE accessory on **Radar** and tap **Enable paired accessory beeps**. Turn up media volume. Stronger signals give faster beeps. The cue stops after three seconds without a fresh reading, when deselected, or when you leave Radar. Turn it off with **Mute beeps** or in Settings.
4. **Remote ID** shows unverified BLE frame categories, including message packs where supported. No aircraft or operator position is decoded. Wi-Fi Remote ID is unsupported.

### Reading Wi-Fi spectrum

Tap the spectrum preview on **Radar** to open the full chart. Select a band and tap near a primary frequency or use the channel list. Each dot is the strongest recent RSSI for a primary frequency and reported span. Curves visualize channel widths, including separate 80 + 80 MHz segments where reported. A missing center leaves only a primary reading. The history below has a fixed full-band scale and places the newest update first. A gap means no sample. This phone view cannot measure continuous RF power, noise floor or interference.

### Recording a survey

1. Check that Radar shows **LIVE OBSERVATIONS** to include fresh aggregate radio samples. To record only your route, leave scanning paused.
2. Grant precise location on **Map**. Wait for a fresh GPS fix with reported accuracy of 25 m or better. Hold the map until the red marker appears, or pan and tap **Pin center**. Tap **Unpin** to clear it. The dashed line shows a direct bearing, without street routing.
3. Tap **Start wardriving**. Keep the app in the foreground. After you stop, choose **JSON** for time-stamped receiver samples or **GeoJSON** for geographic features. The [map guide](MAP_CONFIGURATION.md) explains the fields and limits.

### Checking a companion

**Term** opens the HUNTWARE diagnostics console. Type `whoami`, `uname -a`, `date`, `uptime` or `lsusb` for local information. Use the arrow keys or on-screen arrows to edit a previous command. `history` shows up to 32 commands from this visit. `clear` resets the history and output. The prompt accepts only listed commands and has no system shell access.

Connect via USB OTG and open **Term**. Use `/detect` to review the inventory. Choose **Connect** for a single serial port or select one in **Hardware**. Allow Android’s USB prompt and wait for the firmware profile. A serial driver alone cannot confirm the board model.

- `/wifi` and `/ble` summarize local phone diagnostics. `/alerts` reads deauthentication and disassociation counters from compatible passive firmware. A management event by itself does not establish an attack.
- The built-in lab commands on supported firmware produce clearly labelled synthetic events. The diagnostics-only build keeps its radios off.
- `/firmware` opens the same review flow as **Firmware**. Back up your board independently first. Use only a trusted, matching WROOM-32 ZIP with `bootloader.bin`, `partitions.bin` and `firmware.bin`. After confirmation, the installer erases the affected sectors and checks the bytes written. Read the [update limits](docs/HARDWARE_PROTOCOL_V1.md) before connecting a board.

## Data and privacy

- The map records your route only after you choose **Start wardriving**. A dot marks the receiver. Counts cover observations within five seconds of the accepted GPS fix. No per-device identifiers are written to new routes.
- One saved session is kept locally. Export before clearing. Older installations can have an existing identifier-bearing session. This version omits those identifiers from JSON and GeoJSON. Clearing the session deletes the local legacy copy.
- Online maps request the viewed area from OpenStreetMap. The map automatically uses its private tile cache. Offline coverage is incomplete.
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
