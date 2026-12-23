---
version: 2.5.0-rc01
build_run: 51286132079
---

Requires **Android 10 or newer**. Open **More → Settings** to choose your sources, then tap **Start scan** on the Overview screen. You can use the phone sensors without an ESP32.

## What's new

- **Overview** plots signal strength against the age of each reading. Start a scan when you're ready and pause it to clear live readings.
- **Channels** shows up to 24 Wi-Fi updates. Export frequency totals as CSV or switch to the table to compare readings.
- **Map** records your phone's route on request. Export it as GeoJSON with observation counts and no device identifiers. The file includes your precise coordinates.
- **Hardware** checks the ESP32 board profile, flash capacity and package layout before you can confirm an update.
- **Field guide** answers common questions offline. You can also supply a compatible LiteRT-LM model for on-device explanations.

## Upcoming

- Compare recorded routes with known GPS reference points and check battery use on physical phones.
- Test USB reconnection, firmware updates and recovery on 2 MB and 4 MB ESP32-WROOM-32 boards.
- Review translations and screen-reader navigation before signing a stable build.

## Test results

All 32 unit tests and Android lint passed. Three [app tests](https://github.com/n00rzday1-ship-it/NHSpectrum/actions/runs/51286132083) passed on each of the Android 10 and 15 emulators. The [four firmware builds](https://github.com/n00rzday1-ship-it/NHSpectrum/actions/runs/51286132068) also passed. Physical devices and flashing still need testing.
