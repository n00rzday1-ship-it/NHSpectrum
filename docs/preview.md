---
version: 0.09
build_run: 52082486109
---

**NHSpectrum V.0.09 · Created by Noorzzz**

## Listen to a selected signal

Choose a reading on **Radar** or open its details in **Scan**, then tap **Signal beep**. This works for Wi-Fi scans, paired and unpaired BLE, serving and neighboring cells, signal-only readings and Remote ID hints. Wi-Fi association is optional. The app can use the current link signal when its access point matches. Only one reading sounds at a time.

Faster beeps mean stronger reception. Android can delay scans. Audio pauses on expiry and stops on close or background. Use **Settings → Locator** for mute and **Test beep**. Signal strength alone cannot determine range or direction.

## Read the cellular count

Radar and the notification now count serving links. **Scan → Cell** keeps neighbors and signal-only readings available. Two serving and nine neighbors give two icons on Radar. Physical tower count and location remain unknown.

## Install HUNTWARE over USB

Connect a compatible classic ESP32 board in **Term**. Open **Firmware → Detect ESP32**. Detection restarts the board and checks the ROM and flash ID. No previous HUNTWARE installation is required. Detection does not erase flash.

If auto-reset fails, turn on **Manual BOOT**, hold BOOT, tap EN, release BOOT and retry detection. For a recognized 2 or 4 MiB chip, choose **Review built-in HUNTWARE** or a trusted matching ZIP. Only proceed after a separate backup. Installing replaces bootloader, partition and app sectors. Keep USB power stable throughout. Other ESP families and protected chips are unsupported.

## Checks and remaining work

60 unit tests passed. The build checked both included firmware packages, Android lint and the APK signature. [Android 10 and 15 emulators](https://github.com/n00rzday1-ship-it/NHSpectrum/actions/runs/52082486110) passed 11 tests each. Radio and ROM tests use local fixtures. Playback, live modem reception and a full USB install and restart on physical hardware still need validation.
