# NHSpectrum USB protocol v1

The Android client lists USB devices without opening them. Select the intended serial device in Hardware. If Android grants access the client opens the first port on that selected device at 115200 baud, 8 data bits, no parity and one stop bit. Driver recognition alone conveys no firmware identity.

## Framing

Android writes short ASCII command lines terminated by LF. A session begins with the literal command `hello`. The board returns one UTF-8 JSON object per line. The Android reader buffers split reads, ignores CR, and discards an overlong line through LF. The maximum line is 4,096 bytes.

An illustrative diagnostics response follows.

```json
{"v":1,"type":"hello_ack","seq":1,"uptime_ms":251,"firmware":"huntware-wroom32-health-1.0.0","chip":"ESP32-WROOM-32","flash_size_bytes":2097152,"capabilities":["status","self_test"]}
```

- `hello_ack` reports the build profile. Matching the chip and firmware family enables the known protocol. This is self-reporting and supplies no cryptographic identity.
- `status` reports uptime, free heap and firmware-specific state. The WROOM health profile sends it every five seconds. Use the status button to request it manually. After 18 seconds without a status or hello the Android client drops the profile. The app requests a new hello automatically. For classic HUNTWARE 1.0.1, status also includes the same chip, firmware and flash size as hello. Older status messages cannot establish a new identity on their own. On a fresh link the app requests hello up to five times over about seven seconds and stops after a matching response. If an older board still sends anonymous status, Android requests another hello at most once per 15 seconds. Use **Retry handshake** for a fresh attempt without a flash operation.
- `self_test` returns a boolean, heap and module status. The health profile checks available memory and flash reporting only. It never starts a radio.
- The older WROOM and S3 profiles use additional message types. The console distinguishes explicitly marked simulation messages. USB observations stay separate from Android's measurements and route data.
- Sequence numbers and device uptime are diagnostic. A board reboot can reset both. No cross-device clock alignment, replay protection or authenticated heartbeat is provided.

## Updates

The in-app installer can start from USB serial with no HUNTWARE profile. It checks the classic ESP32 ROM signature, rejects board protection indicators and requires consistent JEDEC IDs with a 2 or 4 MiB capacity. It repeats the check on the same USB session immediately before writing. These checks do not identify the board layout, prove firmware authenticity or provide a backup. Use only a compatible ESP32 development board. ESP32-S3 and other chip families are unsupported.

Automatic detection first asks an existing download session for a sync reply. If the board needs a reset it uses DTR/RTS. For manual entry, hold BOOT, tap EN, then release BOOT before detection. After either detection method, the bridge pauses telemetry and holds the same ROM session for review. Closing setup requests a reset. Tap EN once if hardware reset fails. Disconnect invalidates the selection. For CH340 1a86:7523, Android reads one raw USB packet at a time on the selected input endpoint. A completed idle timeout is normal. Early failures get at most two read retries while the same port is attached. Flash writes are never replayed. The bundled images use a factory app at 0x10000. A trusted custom package must fit this layout. Do not assume support for arbitrary flash layouts or individual binary files.

Use only approved packages for that exact target. The ZIP must contain a bootloader, partition table and application image. The client bounds input, checks entries, reported capacity, image headers, chip ID, flash layout and application slot. The user must confirm sector erasure before the client can write. A checksum confirms transferred bytes only. It cannot prove a trusted source or a successful application boot.

The Android path has no full-flash erase mode, backup or automatic recovery. A power loss can leave an unbootable board. The existing standalone desktop scripts perform a full erase after confirmation and are separate from the Android workflow. Use a spare device with a known recovery process for validation.
