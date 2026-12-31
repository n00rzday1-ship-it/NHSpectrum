# NHSpectrum

Android 10+ radio diagnostics for authorized environments. Scanning runs while the app is visible, once you grant access. The handset supplies Wi-Fi, Bluetooth LE, cellular and GNSS readings. USB companions report their own status separately.

## Android releases

**[Download NHSpectrum V.0.12](https://github.com/n00rzday1-ship-it/NHSpectrum/releases/download/v0.12/NHSpectrum-0.12-debug.apk)** · [Latest APK and checksums](https://github.com/n00rzday1-ship-it/NHSpectrum/releases/latest) · [All releases](https://github.com/n00rzday1-ship-it/NHSpectrum/releases)

This debug-signed preview is for test devices. If Android reports a signing conflict, export your saved route before uninstalling an earlier build. Uninstalling clears local app data.

**Upcoming work** includes checks on SIM-free devices and dual-SIM handsets from different carriers, listening tests with paired accessories and a comparison between ESP32 event counts and the live chart. See the [release checklist](docs/FIELD_REVIEW.md#verification-and-remaining-work) for details.

## App screenshots

These screenshots show the 0.11 interface on a phone. The map and sky view have their GPS coordinates removed. Select a screen to see the full image.

| Startup | Radar | Wi-Fi spectrum | Map | Satellites |
| :--: | :--: | :--: | :--: | :--: |
| [![Startup](docs/screens/boot.webp)](docs/screens/boot.webp) | [![Live signals](docs/screens/radar.webp)](docs/screens/radar.webp) | [![Channel chart](docs/screens/spectrum.webp)](docs/screens/spectrum.webp) | [![Route controls](docs/screens/map.webp)](docs/screens/map.webp) | [![GNSS sky view](docs/screens/satellites.webp)](docs/screens/satellites.webp) |

## Web flasher

[Open the ESP32 web flasher](https://n00rzday1-ship-it.github.io/NHSpectrum/)

**[Download the single-file ESP32 flasher](https://github.com/n00rzday1-ship-it/NHSpectrum/releases/download/v0.12/NHSpectrum-0.12-Flasher.html)** · [Offline flasher ZIP](https://github.com/n00rzday1-ship-it/NHSpectrum/releases/download/v0.12/NHSpectrum-0.12-Web-Flasher.zip) · [SHA-256](https://github.com/n00rzday1-ship-it/NHSpectrum/releases/download/v0.12/NHSpectrum-0.12-Web-Flasher.zip.sha256)

Open **NHSpectrum-0.12-Flasher.html** in desktop Chrome or Edge. It includes the USB installer and firmware. A USB data cable is required. Close any other serial monitor. If using the ZIP, extract the full archive and open **index.html**. On Android use **Term → Firmware** in the APK.

1. Back up your board before installation. Choose **Connect ESP32** and select the serial port. With a CH340 adapter it may appear as USB Serial.
2. If sync fails, turn on **Manual BOOT**. With USB connected, hold **BOOT**, tap **EN**, release **BOOT**, then select **Connect ESP32** again.
3. Check the detected capacity and files. Confirm only if you intend to replace the bootloader, partition table and application. Existing data may become inaccessible. Choose **Install HUNTWARE** and keep USB power connected through verification.
4. After restart, connect in the Android app and check the HUNTWARE reply. If auto-reset did not restart your board, tap **EN** once.

The flasher uses local Web Serial and includes both packages. It supports standard, unprotected classic ESP32 boards with 2 or 4 MiB of flash. Other ESP families and flash sizes are blocked. [Build and test the flasher](web/README.md).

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

### Live and session counts

Radar shows current readings above **Seen**, the number of distinct IDs reported since the session began. The map shows the same session totals alongside live counts, even before you start recording. Its live cell count includes neighbors. Radar plots serving links only. A phone reading tells you where the phone was, so the map leaves transmitter positions unmarked.

- A repeated ID counts once, even after a pause or when a live entry expires. Address rotation can make one device appear under multiple IDs. Hidden Bluetooth addresses and cell levels without a cell ID stay out of **Seen**.
- Cell IDs can share a tower. Remote ID hints overlap with BLE and do not confirm an aircraft.
- Each category keeps up to 10,000 distinct IDs as session-only digests in memory. A plus sign indicates additional IDs. **Settings → Pause and clear readings, history and console** resets the counts. Ending the app process also clears them.

Choose sources under **Settings**. Use **Allow access** to grant precise location and the permissions needed by enabled sources. Android can deny or rate-limit results. If another source needs permission, check **Scan → Allow access**. **Pause** clears live readings and stays in effect across restarts. **Resume** restores automatic foreground scanning. Leaving the app stops scanning and ends route recording. Returning never starts a recording. Stop a connected USB board separately.

Allow notifications to keep an eye on Wi-Fi, BLE, serving cell and Remote ID totals in the notification shade. NHSpectrum removes the RF monitor when you pause scanning or leave the foreground. Remote ID hints are a subset of BLE. The status icon and notification visibility depend on your phone’s system settings.

**Launch animation** controls the skippable logo intro. Android’s animation setting also controls radar motion. **Settings → Interface font** offers System, Hack Mono and Serif. The HUNTWARE prompt always uses monospace.

### Signal beep and Bluetooth

1. Open **Scan → Bluetooth**. The first list shows accessories already paired in Android. **Find accessories** opens the system Bluetooth screen for discovery and pairing. A saved pairing alone cannot confirm presence.
2. Check **BLE advertisements** for live readings. Some accessories use only Classic Bluetooth or stop advertising when connected. If the list is empty, check Bluetooth, device location, Nearby devices permission and the Bluetooth switch in NHSpectrum.
3. Tap a reading in **Radar** or open its details in **Scan**. Choose **Signal beep**. The same control works for Wi-Fi, paired and unpaired BLE, cellular readings and Remote ID hints. Only the selected reading plays. Faster beeps mean a stronger measured signal. A paired accessory also shows a graph of up to 20 smoothed readings.
4. Use **Settings → Locator → Test beep** to check media volume. One saved switch controls all signal sounds. Closing the panel or leaving the foreground stops playback. The sound pauses after 3 seconds without a BLE or Remote ID update, 20 seconds for a cellular reading and 35 seconds for a Wi-Fi scan. The connected access point can also use matching Android link readings. Network scans may update slowly. Signal strength alone cannot give distance or direction.
5. **Remote ID** shows unverified BLE frame categories, including message packs where supported. No aircraft or operator position is decoded. Wi-Fi Remote ID is unsupported.

### Checking cell reception with or without a SIM

Tap **Radar → CELL** or **Scan → Cell**. If you upgraded with the source turned off, tap **Enable cellular**. Turn on phone location and grant precise location. The app checks all available radios even without a SIM. Phone permission enables SIM labels and separate requests for each visible active subscription. Without that permission the app still checks the device-wide cell list.

- **Serving** means the modem reports a registered cell. The Radar count and notification show these links only. For example, two serving and nine neighbor readings display as two signal icons on Radar and eleven cell readings in Scan. Neither count measures physical towers. Tap a row to review its source, age, cellular technology, available identifiers and signal quality.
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

Connect via USB OTG and open **Term**. Use `/detect` to review the inventory. Choose **Connect** for a single serial port or select one in **Hardware**. Allow Android’s USB prompt. Release BOOT and wait for **HUNTWARE ready** and the firmware version. If an installed board stays at **USB open**, tap **EN** once with BOOT released, then choose **Retry handshake**. A serial connection alone does not establish which firmware is running.

If you flashed on a laptop, use **Check HUNTWARE** on the [web flasher](https://n00rzday1-ship-it.github.io/NHSpectrum/) to read the version before moving the board to Android. This check sends only `hello` and leaves flash unchanged. A board running `huntware-wroom32-1.0.0` can connect directly. The new `1.0.1` build also identifies itself in its five-second status messages.

- `/wifi` and `/ble` summarize local phone diagnostics. `/alerts` reads deauthentication and disassociation counters from compatible passive firmware. A management event by itself does not establish an attack.
- The built-in lab commands on supported firmware produce clearly labelled synthetic events. The diagnostics-only build keeps its radios off.
- `/firmware` opens the firmware manager. Existing HUNTWARE commands such as `self-test` require a successful firmware handshake.

### First installation on a classic ESP32 development board

1. Back up the device separately. Use a compatible, unprotected classic ESP32 with 2 or 4 MiB of flash and a stable USB data connection. The app cannot back up or recover a damaged installation. Never assume a board model from its USB adapter.
2. Choose **Term → Firmware**. If the companion is already running, choose **Update or reinstall…** only if you want to change the installed build. **Detect ESP32** checks the ROM chip signature and flash ID. Detection does not erase flash. The existing firmware does not need to speak HUNTWARE.
3. If automatic reset fails, enable **Manual BOOT**, hold **BOOT**, tap **EN**, release **BOOT**, then tap **Detect ESP32**. After detection keep the same USB connection open and leave both buttons released. **Close** exits download mode. If the board stays in download mode, press **EN** once.
4. Choose **Review built-in HUNTWARE** in the published APK for the detected size. Alternatively select a trusted ZIP for the same board containing `bootloader.bin`, `partitions.bin` and `firmware.bin`. Review the [update limits](docs/HARDWARE_PROTOCOL_V1.md). **Erase sectors and install** replaces the bootloader, partition table and application. Existing data may become inaccessible. Keep USB connected through verification and restart.
5. Check that HUNTWARE reports its profile after reboot. A verified transfer alone cannot confirm a successful boot. If needed, press **EN** and reconnect.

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

### Publishing the next Android APK

After a successful Android build on `main`, set the new version and build run ID in [the release notes](docs/preview.md). Update the download links and regenerate [the web flasher](web/README.md) with that build’s web assets. Pushing the notes to main runs [Publish Android APK](https://github.com/n00rzday1-ship-it/NHSpectrum/actions/workflows/preview.yml). It checks the package, signature, version and bundled firmware, publishes the test APK under a new tag, then verifies its SHA-256 digest in [Latest](https://github.com/n00rzday1-ship-it/NHSpectrum/releases/latest). Routine builds remain in Actions until selected for publication.

### Firmware

The [firmware workflow](https://github.com/n00rzday1-ship-it/NHSpectrum/actions/workflows/firmware-wroom.yml) also produces standalone packages. For the same built-in first-install packages as the preview, install PlatformIO and run `python tools/bundle_companion.py` before Gradle. The 4 MiB phone build uses a factory app partition so a previously selected OTA slot cannot redirect the boot. The CI build checks both ZIPs inside the final debug APK. A plain Gradle build without these assets supports importing a local ZIP.

## Engineering notes

- [Audit, implementation decisions and outstanding checks](docs/FIELD_REVIEW.md)
- [Runtime capabilities](docs/CAPABILITY_MATRIX.md)
- [USB protocol and update limits](docs/HARDWARE_PROTOCOL_V1.md)
- [Map behavior](MAP_CONFIGURATION.md)
