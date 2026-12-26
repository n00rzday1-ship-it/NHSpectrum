# NHSpectrum

Android 10+ radio diagnostics for authorized environments. Scanning runs while the app is visible, once you grant access. The handset supplies Wi-Fi, Bluetooth LE, cellular and GNSS readings. USB companions report their own status separately.

## Android releases

**[Download NHSpectrum V.0.08](https://github.com/n00rzday1-ship-it/NHSpectrum/releases/download/v0.08/NHSpectrum-0.08-debug.apk)** · [Release notes and checksum](https://github.com/n00rzday1-ship-it/NHSpectrum/releases/tag/v0.08) · [All releases](https://github.com/n00rzday1-ship-it/NHSpectrum/releases)

This debug-signed preview is for test devices. If Android reports a signing conflict, export your saved route before uninstalling an earlier build. Uninstalling clears local app data.

**Upcoming work** includes checks on SIM-free devices and dual-SIM handsets from different carriers, listening tests with paired accessories and a comparison between ESP32 event counts and the live chart. See the [release checklist](docs/FIELD_REVIEW.md#verification-and-remaining-work) for details.

## Using the app

| View | What it shows |
| --- | --- |
| Radar | Tap a counter to filter, then tap a signal for its strength and age. Stronger readings sit closer to the center. Icons use angular spacing for readability. Only the red map-pin arrow indicates a direction. |
| Scan | Review recent readings and advertised Wi-Fi security. Tap **Wi-Fi spectrum** for channel widths, peak readings and 24 updates of history. Export channel peaks as CSV. |
| Map | Tap the crosshair to follow your location. Long-press the map or use **Pin center** to set a destination. Follow the dashed red guide and record your phone’s path in solid red. Export a session as JSON or GeoJSON. |
| Satellites | Check which satellites the phone uses for a fix. Tap a plotted dot or row for live measurements. A ring marks use in the fix. North is up and the center is overhead. |
| Hardware | Review permissions and USB status, open the field guide or view the last minute of ESP32 management events. |
| Term | Connect a USB companion, run diagnostics and review a firmware update. Type `/help` for available commands. |
| Settings | Choose scan sources, locator sound, battery saver, launch animation, language, accent and font. |

Choose sources under **Settings**. Use **Allow access** to grant precise location and the permissions needed by enabled sources. Android can deny or rate-limit results. If another source needs permission, check **Scan → Allow access**. **Pause** clears live readings and stays in effect across restarts. **Resume** restores automatic foreground scanning. Leaving the app stops scanning and ends route recording. Returning never starts a recording. Stop a connected USB board separately.

Allow notifications to keep an eye on Wi-Fi, BLE, cell and Remote ID totals in the notification shade. NHSpectrum removes the RF monitor when you pause scanning or leave the foreground. Remote ID hints are a subset of BLE. The status icon and notification visibility depend on your phone’s system settings.

**Launch animation** controls the skippable logo intro. Android’s animation setting also controls radar motion. **Settings → Interface font** offers System, Hack Mono and Serif. The HUNTWARE prompt always uses monospace.

### Bluetooth and sound

1. Open **Scan → Bluetooth**. The first list shows accessories already paired in Android. **Find accessories** opens the system Bluetooth screen for discovery and pairing. A saved pairing alone cannot confirm presence.
2. Check **BLE advertisements** for live readings. Some accessories use only Classic Bluetooth or stop advertising when connected. If the list is empty, check Bluetooth, device location, Nearby devices permission and the Bluetooth switch in NHSpectrum.
3. In **Radar → BLE**, tap your paired accessory and choose **Locate my accessory**. Move slowly. The graph keeps up to 20 smoothed readings. Faster beeps indicate stronger reception. A wall, your grip or a change in transmit power can also affect reception. Signal strength alone cannot give left or right, or a distance in metres.
4. Use **Settings → Locator → Test beep** to check media volume. The sound switch there and the switch in the locator share one saved preference. You can follow the graph silently. Sound stops when you close the locator, leave the foreground or go three seconds without a fresh reading.
5. **Remote ID** shows unverified BLE frame categories, including message packs where supported. No aircraft or operator position is decoded. Wi-Fi Remote ID is unsupported.

### Checking cell reception with or without a SIM

Tap **Radar → CELL** or **Scan → Cell**. If you upgraded with the source turned off, tap **Enable cellular**. Turn on phone location and grant precise location. The app checks all available radios even without a SIM. Phone permission enables SIM labels and separate requests for each visible active subscription. Without that permission the app still checks the device-wide cell list.

- **Serving** means the modem reports a registered cell. On a dual-SIM phone, look for the SIM 1 and SIM 2 labels when supplied. Open a reading for operator, network code, technology, signal, channel, cell ID and available quality and band information.
- **Neighbor** includes other networks when Android supplies them. The phone may withhold identifiers or return no observations with a SIM removed. Several cells can belong to one physical tower.
- **Signal only** means a recent power measurement without enough identifying information. Android 11 and later can also provide separate SIM signal levels. These readings stay out of cell totals in the notification and route. If the list is empty, check the status for blocked permissions, airplane mode, timeouts or an unavailable modem. Android may give no recent reports even in a covered area.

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

### Reading the ESP32 waterfall

After connecting a compatible passive HUNTWARE board, open **Hardware → Deauth waterfall**. Wait for its status. Choose **Start passive monitor** if stopped. Check that the highlighted 2.4 GHz channel matches the channel you expect. The board listens on one channel at a time. Use **Stop passive monitor** to stop it.

Each row covers one second of USB arrival time. The newest row is at the top. Red marks deauthentication, amber marks disassociation, and brighter marks mean more frames. Blue shows peak received strength. Tap a mark to read its time, channel, counts and strength. Check the queue drop total for missed frames. The 60-second window excludes lab simulations. A blank area means no event was received there. This event history cannot provide an SDR noise floor or prove an attack.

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
