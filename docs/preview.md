---
version: 0.10
build_run: 52771578430
---

### ESP32 installation over USB

- Open **Term → Firmware → Connect USB**. Grant Android USB access and select **Detect ESP32**. An existing HUNTWARE installation is optional.
- Once connected, detection holds the ROM session through review. Release BOOT, leave the cable plugged in and choose **Review built-in HUNTWARE → Erase sectors and install**. The app rechecks the chip and flash ID before writing.
- If automatic reset fails, enable **Manual BOOT**, hold BOOT, tap EN once, release BOOT and select **Detect ESP32**. The CH340 read path retries transient USB status errors twice. A disconnect invalidates the review.
- On desktop, use Chrome or Edge. For offline installation, extract the entire flasher ZIP and open **index.html**. Both methods include the same 2 MiB and 4 MiB packages.

Back up the board first. Only use compatible, unprotected classic ESP32 boards. Writing the bootloader, partition table and application can make previous data inaccessible. Keep power connected until verification finishes. Check for a HUNTWARE response after restart.

Tested with 63 Android unit tests, 11 UI tests on each of Android 10 and 15, and seven simulated web installer tests. Physical CH340, OTG power and board boot remain to be verified.
