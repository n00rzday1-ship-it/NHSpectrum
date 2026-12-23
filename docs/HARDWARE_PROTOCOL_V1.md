# NHSpectrum USB protocol v1

The Android client lists USB devices without opening them. Select the intended serial device in Hardware. If Android grants access the client opens the first port on that selected device at 115200 baud, 8 data bits, no parity and one stop bit. Driver recognition alone conveys no firmware identity.

## Framing

Android writes short ASCII command lines terminated by LF. A session begins with the literal command `hello`. The board returns one UTF-8 JSON object per line. The Android reader buffers split reads, ignores CR, and discards an overlong line through LF. The maximum line is 4,096 bytes.

An illustrative diagnostics response follows.

```json
{"v":1,"type":"hello_ack","seq":1,"uptime_ms":251,"firmware":"huntware-wroom32-health-1.0.0","chip":"ESP32-WROOM-32","flash_size_bytes":2097152,"capabilities":["status","self_test"]}
```

- `hello_ack` reports the build profile. Matching the chip and firmware family enables the known protocol. This is self-reporting and supplies no cryptographic identity.
- `status` reports uptime, free heap and firmware-specific state. The WROOM health profile sends it every five seconds. Use the status button to request it manually. After 18 seconds without a status or hello the Android client drops the profile. Request hello again to re-identify it.
- `self_test` returns a boolean, heap and module status. The health profile checks available memory and flash reporting only. It never starts a radio.
- The older WROOM and S3 profiles use additional message types. The console distinguishes explicitly marked simulation messages. USB observations stay separate from Android's measurements and route data.
- Sequence numbers and device uptime are diagnostic. A board reboot can reset both. No cross-device clock alignment, replay protection or authenticated heartbeat is provided.

## Updates

The Android updater is limited to recognized classic ESP32-WROOM-32 profiles reporting 2 MiB or 4 MiB flash. A profile is a build target. Verify the physical module and flash capacity independently. The S3 and unknown or older firmware without capacity are blocked.

Use only approved packages for that exact target. The ZIP must contain a bootloader, partition table and application image. The client bounds input, checks entries, reported capacity, image headers, chip ID, flash layout and application slot. The user must confirm sector erasure before the client can write. A checksum confirms transferred bytes only. It cannot prove a trusted source or a successful application boot.

The Android path has no full-flash erase mode, backup or automatic recovery. A power loss can leave an unbootable board. The existing standalone desktop scripts perform a full erase after confirmation and are separate from the Android workflow. Use a spare device with a known recovery process for validation.
