# NHSpectrum

Android 10+ radio diagnostics for authorized environments. Scanning runs while the app is visible, once you grant access. The handset supplies Wi-Fi, Bluetooth LE, cellular and GNSS readings. USB companions report their own status separately.

## Android releases

**[Download NHSpectrum 0.17](https://github.com/n00rzday1-ship-it/NHSpectrum/releases/download/v0.17/NHSpectrum-0.17-debug.apk)** · [Latest APK and checksums](https://github.com/n00rzday1-ship-it/NHSpectrum/releases/latest) · [All releases](https://github.com/n00rzday1-ship-it/NHSpectrum/releases)

**Moving from the 0.16 test build** — Back up saved routes and export counts from **Scan log** first. Keep a copy of any model file in Downloads. These debug builds use different certificates, so remove 0.16 before installing 0.17. Uninstalling clears private app data. **HUNTWARE 1.1.0 needs no reflash for this update.**

This debug-signed preview is for test devices. Future in-place updates require a consistent [Android signing identity](https://developer.android.com/studio/publish/app-signing).

**Upcoming work** includes checks on SIM-free devices and dual-SIM handsets from different carriers, listening tests with paired accessories and a comparison between ESP32 event counts and the live chart. See the [release checklist](docs/FIELD_REVIEW.md#verification-and-remaining-work) for details.

## App screenshots

The five phone screenshots below show the 0.11 interface. See the [0.17 Radar cards](#live-and-session-counts), [0.16 activity waterfall](#reading-wi-fi-and-ble-activity) and [route test](docs/screens/route-test.png). The map and sky view have their GPS coordinates removed. Select a screen to see the full image.

| Startup | Radar | Wi-Fi spectrum | Map | Satellites |
| :--: | :--: | :--: | :--: | :--: |
| [![Startup](docs/screens/boot.webp)](docs/screens/boot.webp) | [![Live signals](docs/screens/radar.webp)](docs/screens/radar.webp) | [![Channel chart](docs/screens/spectrum.webp)](docs/screens/spectrum.webp) | [![Route controls](docs/screens/map.webp)](docs/screens/map.webp) | [![GNSS sky view](docs/screens/satellites.webp)](docs/screens/satellites.webp) |

## Web flasher

[Open the ESP32 web flasher](https://n00rzday1-ship-it.github.io/NHSpectrum/)

**[Download the single-file ESP32 flasher](https://github.com/n00rzday1-ship-it/NHSpectrum/releases/download/v0.17/NHSpectrum-0.17-Flasher.html)** · [Offline flasher ZIP](https://github.com/n00rzday1-ship-it/NHSpectrum/releases/download/v0.17/NHSpectrum-0.17-Web-Flasher.zip) · [SHA-256](https://github.com/n00rzday1-ship-it/NHSpectrum/releases/download/v0.17/NHSpectrum-0.17-Web-Flasher.zip.sha256)

The installer uses your display preference. The sun and moon switch between [white](docs/screens/flasher-white.png) and [black](docs/screens/flasher-black.png). The browser saves your choice on this device.

**HUNTWARE 1.1.0** · [2 MiB WROOM bundle](https://github.com/n00rzday1-ship-it/NHSpectrum/releases/download/v0.17/HUNTWARE-1.1.0-WROOM32-2MB.zip) · [4 MiB WROOM bundle](https://github.com/n00rzday1-ship-it/NHSpectrum/releases/download/v0.17/HUNTWARE-1.1.0-WROOM32-4MB.zip). Each archive holds the three matching binaries. The web flasher already includes both sets and selects the detected capacity.

Open **NHSpectrum-0.17-Flasher.html** in desktop Chrome or Edge. It includes the USB installer and firmware. A USB data cable is required. Close any other serial monitor. If using the ZIP, extract the full archive and open **index.html**. On Android, **Term → Firmware**, the `/firmware` command and **Hardware → Open web flasher** open the same website. **Copy link** lets you move the address to your computer.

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
| Term | Connect a USB companion, run diagnostics and open the web flasher. Type `/help` for available commands. |
| Settings | Choose scan sources, locator sound, battery saver, launch animation, language, accent and font. |

### Live and session counts

<p align="center"><img src="docs/screens/radar-counters.png" width="540" alt="Radar cards with saved totals above live Now counts"></p>

*Android 15 emulator with example counts.*

The large number on each **Radar** card is the saved **Log** total. **Now** counts current readings across all Radar pages, before filtering. Pausing clears the live readings and preserves the totals. Tap a card to filter the plot and tap it again to show all radios. Map continues to show current counts.

Open **Scan log** from **Map** or **Settings** for the separate **Seen** column. Only the four log totals and their limit flags persist between sessions.

| Label | Meaning |
| --- | --- |
| Now | Live readings only. Radar and Map use serving cells. Scan log includes neighbors. |
| Seen | Distinct reported IDs in this app session. Pausing, resuming and expiring a reading preserve this count. |
| Log | Sum of the session counts. A device can count again after a fresh launch or an address change. |

Radar shows the age of the latest Wi-Fi measurement. A fresh batch replaces the previous one, including a successful empty result. Failed scans and cached notifications never advance the timestamp. Wi-Fi results must be at most 12 seconds old on arrival. A display window bridges the normal 30-second request interval. [Android can delay scans](https://developer.android.com/develop/connectivity/wifi/wifi-scan). A gap only means the phone has no current measurement.

| Display limit | Normal | Battery saver |
| --- | ---: | ---: |
| Wi-Fi | 36 s | 66 s |
| BLE and Remote ID hints | 12 s | 12 s |
| Cell | 20 s | 65 s |

The app checks ages each second. While Map already has a good GPS fix, moving more than 80 m from the current reference point discards older readings. This is a receiver movement check. It cannot calculate the distance to another device. Pausing clears the current readings.

Each category holds up to 10,000 session-only ID digests in memory. A plus sign means the limit was exceeded. Hidden Bluetooth addresses and cells without a usable identity stay out of **Seen**. Multiple cells can share one tower. Remote ID hints overlap with BLE.

- **Scan log** shows temporary labels for current observations, grouped by source. Wi-Fi rows show advertised security. BLE shows pairing status where available. Cell protection is unknown and Remote ID hints are unverified. Reopening the dialog generates new labels.
- **Export counts CSV** saves category totals. **Export summary CSV** groups current readings by security or role with counts and peak dBm. Both files omit names, individual identifiers and coordinates. There is no WiGLE upload.
- **Clear scan log → Pause and clear** pauses phone scans, resets all counts and clears recent readings, Wi-Fi channel history, console and waterfall. A connected board can send new messages. **Map → Clear route** handles saved routes separately.
- A TV, headphones, watch, car, mesh or other symbol is a hint from a display name or advertised service. Tap it to check Wi-Fi or BLE. Ambiguous names keep the radio icon. On Map, grouped icons attach to the green hand pin for readings within five seconds of the GPS fix. Tap a symbol for counts and peak strength. For a paired, advertising BLE accessory, choose **My accessory** to see signal changes as you walk. The pin marks the phone. Signal strength alone cannot locate a transmitter.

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

1. Check that the **Pause** button is visible on Radar to include fresh aggregate radio samples. To record only your route, leave scanning paused.
2. Grant precise location on **Map**. Wait for a fresh GPS fix with reported accuracy of 25 m or better. Hold the map until the red marker appears, or pan and tap **Pin center**. Tap **Unpin** to clear it. The dashed line shows a direct bearing, without street routing.
3. Tap **Start wardriving** to save the first fix. The recording button stays visible above navigation when you scroll through the map controls. Walk a few metres. The next accepted fix draws a solid red line back to the start. A translucent tip previews movement between accepted points. Only the solid line contributes to distance. You can change tabs. Keep the app in the foreground. After you stop, choose **JSON** for time-stamped receiver samples or **GeoJSON** for geographic features. The [map guide](MAP_CONFIGURATION.md) explains the fields and limits.

<p align="center">
  <a href="docs/screens/route-test.png"><img src="docs/screens/route-test.png" alt="Simulated GPS walk with the red start point, outlined route and green hand pin after returning from Scan" width="300"></a>
</p>

*Android 15 emulator with three synthetic fixes near zero latitude and longitude. The water background is expected at this test location. The live counts belong to the virtual phone.*

### Checking a companion

**Term** opens the HUNTWARE diagnostics console. Type `whoami`, `uname -a`, `date`, `uptime` or `lsusb` for local information. Use the arrow keys or on-screen arrows to edit a previous command. `history` shows up to 32 commands from this visit. `clear` resets the history and output. The prompt accepts only listed commands and has no system shell access.

Connect via USB OTG and open **Term**. Use `/detect` to review the inventory. Choose **Connect** for a single serial port or select one in **Hardware**. Allow Android’s USB prompt. Release BOOT and wait for **HUNTWARE ready** and the firmware version. If an installed board stays at **USB open**, tap **EN** once with BOOT released, then choose **Retry handshake**. A serial connection alone does not establish which firmware is running.

If you flashed on a laptop, use **Check HUNTWARE** on the [web flasher](https://n00rzday1-ship-it.github.io/NHSpectrum/) to read the version before moving the board to Android. This check sends only `hello` and leaves flash unchanged. A board running `huntware-wroom32-1.0.0` can connect directly. Versions 1.0.1 and 1.1.0 also identify themselves in status messages.

- `/wifi` and `/ble` summarize local phone diagnostics. `/alerts` reads deauthentication and disassociation counters from compatible passive firmware. A management event by itself does not establish an attack.
- The built-in lab commands on supported firmware produce clearly labelled synthetic events. The diagnostics-only build keeps its radios off.
- **Firmware** opens the [web flasher](https://n00rzday1-ship-it.github.io/NHSpectrum/). The app never enters ROM mode or writes to flash.
- Earlier firmware with a stopped monitor can report **Radio NOT_READY** before first use. For a radio check, repeat the self-test while the monitor is active. If the radio still reports an error, save the exact message before disconnecting.
- Repeated identical monitor status lines are hidden. Type **status** to request another reading.

### Using the field guide

**Hardware → Field guide** answers common questions offline. Try “Who invented Bluetooth?”, “What does Wi-Fi stand for?”, “How do I improve my Wi-Fi?”, “What is phishing?” or “എന്താണ് വൈഫൈ?”. Use **Scan status** for live diagnostics. A built-in answer appears once, even when AI is enabled. Other questions can use an optional text model on 64-bit Android.

1. Tap **AI model → Download Qwen3** or [download the 347 MB Qwen3-0.6B file](https://huggingface.co/litert-community/Qwen3-0.6B-int4/resolve/main/qwen3_0.6b_nothink_q4_block32_ekv1280.litertlm?download=true). Check the [model card](https://huggingface.co/litert-community/Qwen3-0.6B-int4). Leave room for a private copy and runtime cache.
2. Return to **AI model → Choose model** and pick `qwen3_0.6b_nothink_q4_block32_ekv1280.litertlm`. Keep the filename so the app checks the [published SHA-256](https://huggingface.co/litert-community/Qwen3-0.6B-int4/blob/main/qwen3_0.6b_nothink_q4_block32_ekv1280.litertlm). Allow time for a test reply. An access-denied page, a Git LFS pointer, a .task file and a partial download cannot be used as models.
3. Once the test succeeds the app remembers the model and switch across tabs and restarts. Switch **Use on-device AI** off to use only built-in answers. **Delete local model** frees the app copy. **Clear** removes the current conversation. Up to 20 answers stay in memory during the session. General questions run locally as individual prompts. The guide recognizes a short follow-up about who invented Bluetooth.
4. Use only trusted LiteRT-LM text files up to 3 GiB. Phone memory and model support vary. If a replacement fails validation the existing model stays available. The built-in guide works without a model. AI replies can be wrong and cannot start scans, operate hardware or determine a transmitter’s position.

### Reading Wi-Fi and BLE activity

Start phone scanning. For combined results, connect an ESP32-WROOM-32 running HUNTWARE 1.1.0 in **Term**, then select **Hardware → Deauth waterfall → Start passive monitor**. In **Wi-Fi & BLE activity**, check the active receiver and channel. The upper graph shows the latest count distribution for each receiver. The label above it shows the total IDs and reading age. The board alternates six seconds of fixed-channel Wi-Fi with three seconds of passive BLE. During the BLE window it cannot see Wi-Fi management events. If BLE initialization fails, the chart reports Wi-Fi only.

**Radar** and **Hardware** share 12-second red warnings. A matching pattern from both receivers gets one **Phone + ESP32** label. The label describes coincident evidence, without establishing that both saw the same source. Counts stay separate. The board does not add devices to the phone radar or GPS log.

| Warning | Evidence | Also consistent with |
| --- | --- | --- |
| Possible spam | Repeated names on many distinct IDs or many strong advertisements in a narrow strength range | Crowds, rotating addresses or a dense managed network |
| Possible interference or jamming | Both the number of IDs and the strongest reading fall sharply for two non-empty windows after three baseline windows | Movement, obstruction or normal radio changes |
| Possible evil twin | One visible name on different IDs has conflicting security. The phone checks open against WPA or WEP in one batch. ESP32 checks the privacy bit twice on both sides on the selected channel. | Guest networks or a planned security change |

Tap a four-second row to inspect one part of the last two minutes. New rows appear at the top. Each lane shows the largest completed count per 5 dB band for that receiver. Blue to red means increasing density. A red edge marks a warning. Gaps have no sample. This measures received advertisements and cannot provide a continuous RF spectrum, prove intent or confirm an attacker. Keep auto-connect off for unfamiliar networks and check unexpected changes with the network owner.

<p align="center">
  <a href="docs/screens/activity-test.png"><img src="docs/screens/activity-test.png" alt="Test data showing separate phone and ESP32 receivers, two Wi-Fi warnings combined into one red message and a BLE observation gap" width="360"></a>
</p>

*Android emulator with synthetic counts for display testing. Real captures depend on the listening windows and may have longer gaps.*

### Reading the ESP32 waterfall

After connecting a compatible passive HUNTWARE board, open **Hardware → Deauth waterfall**. Wait for its status. Choose **Start passive monitor** if stopped. Check the reported 2.4 GHz channel. The board listens on one channel at a time. Use **Stop passive monitor** to stop it.

<p align="center">
  <a href="docs/screens/waterfall-test.png"><img src="docs/screens/waterfall-test.png" alt="NHSpectrum 0.15 burst view with a rate plot and red and amber events on a blue background" width="340"></a>
</p>

*Android 15 emulator screenshot with labelled test data. The app draws only received management events during normal use.*

**Burst view** plots the last minute of packet rates, with the newest point at the right and the newest waterfall row at the top. Cyan traces deauthentication and amber traces disassociation. The blue background contains only reported bursts. Wider bands represent more packets per second on a logarithmic scale. The red and amber centres distinguish the two frame types. Tap a row to read both counts.

In **Channels**, the cyan plot shows peak received signal by channel. The newest row below it is the last second of USB arrivals. Red marks deauth, amber marks disassociation. The **D/s** bars show deauth counts per second. Tap a mark to see the count, channel and peak strength. The three-second badge highlights recent activity. The main totals and peak rate cover the last 60 rows. Blank channels have no reported events. Queue drops appear only when reported and nonzero. Simulations stay out of the plot. This event view cannot measure continuous RF power or establish that an attack occurred.

## Data and privacy

- The map records your route only after you choose **Start wardriving**. A green hand pin marks the receiver. Counts cover observations within five seconds of the accepted GPS fix. No per-device identifiers are written to new routes.
- One saved session is kept locally. Export before clearing. Older installations can have an existing identifier-bearing session. This version omits those identifiers from JSON and GeoJSON. Clearing the session deletes the local legacy copy.
- Online maps request the viewed area from OpenStreetMap. The map automatically uses its private tile cache. Offline coverage is incomplete.
- **Hardware → Field guide** works with built-in responses. For optional on-device explanations, import a trusted compatible text model in LiteRT-LM format and wait for the on-device test. No model or cloud API key ships in the APK. Generated text may be inaccurate. The guide cannot issue board commands.
- Technical exports, console output and crash reports can be sensitive. Review before sharing.

## Build and verify

Use JDK 17 and Android SDK platform 35. The wrapper selects Gradle 8.9.

```sh
./gradlew testDebugUnitTest lintDebug assembleDebug assembleRelease
./gradlew connectedDebugAndroidTest
```

The second command needs a clean English emulator. The [Android build](https://github.com/n00rzday1-ship-it/NHSpectrum/actions/workflows/build.yml) produces a test APK, an unsigned release APK and test reports. The debug APK is for installation on test devices. Production distribution requires the owner's signing key and device validation. Never commit signing credentials.

### Publishing the next Android APK

After a successful Android build on `main`, set the new version and build run ID in [the release notes](docs/preview.md). Update the download links and regenerate [the web flasher](web/README.md) with that build’s web assets. Pushing the notes to main runs [Publish Android APK](https://github.com/n00rzday1-ship-it/NHSpectrum/actions/workflows/preview.yml). It checks the package, signature, version and web firmware hashes, publishes the test APK under a new tag, then verifies its SHA-256 digest in [Latest](https://github.com/n00rzday1-ship-it/NHSpectrum/releases/latest). Routine builds remain in Actions until selected for publication.

### Firmware

The [firmware workflow](https://github.com/n00rzday1-ship-it/NHSpectrum/actions/workflows/firmware-wroom.yml) also produces standalone packages. For the web packages and related fixture tests, install PlatformIO and g++ with UBSan and run `python tools/bundle_companion.py`. The ZIPs live in `build/desktop-packages`. The CI build verifies both bundles remain outside the Android APK. See [web build steps](web/README.md).

## Engineering notes

- [Audit, implementation decisions and outstanding checks](docs/FIELD_REVIEW.md)
- [Runtime capabilities](docs/CAPABILITY_MATRIX.md)
- [USB protocol and update limits](docs/HARDWARE_PROTOCOL_V1.md)
- [Map behavior](MAP_CONFIGURATION.md)
