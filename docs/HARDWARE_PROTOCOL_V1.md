# NHSpectrum USB protocol v1

The Android client lists USB devices without opening them. Select the intended serial device in Hardware. If Android grants access the client opens the first port on that selected device at 115200 baud, 8 data bits, no parity and one stop bit. Driver recognition alone conveys no firmware identity.

## Framing

Android writes short ASCII command lines terminated by LF. A session begins with the literal command `hello`. The board returns one UTF-8 JSON object per line. The Android reader buffers split reads, ignores CR, and discards an overlong line through LF. The maximum line is 4,096 bytes.

An illustrative diagnostics response follows.

```json
{"v":1,"type":"hello_ack","seq":1,"uptime_ms":251,"firmware":"huntware-wroom32-health-1.0.0","chip":"ESP32-WROOM-32","flash_size_bytes":2097152,"capabilities":["status","self_test"]}
```

- `hello_ack` reports the build profile. Matching the chip and firmware family enables the known protocol. This is self-reporting and supplies no cryptographic identity.
- `status` reports uptime, free heap and firmware-specific state. The WROOM health profile sends it every five seconds. Use the status button to request it manually. After 18 seconds without a status or hello the Android client drops the profile. The app requests a new hello automatically. For classic HUNTWARE 1.0.1 and 1.1.0, status also includes the same chip, firmware and flash size as hello. Older status messages cannot establish a new identity on their own. On a fresh link the app requests hello up to five times over about seven seconds and stops after a matching response. If an older board still sends anonymous status, Android requests another hello at most once per 15 seconds. Use **Retry handshake** for a fresh attempt without a flash operation.
- `self_test` returns a boolean, heap and module status. The health profile checks available memory and flash reporting only. It never starts a radio.
- The older WROOM and S3 profiles use additional message types. The console distinguishes explicitly marked simulation messages. USB observations stay separate from Android's measurements and route data.
- Sequence numbers and device uptime are diagnostic. A board reboot can reset both. No cross-device clock alignment, replay protection or authenticated heartbeat is provided.

## HUNTWARE 1.1.0 activity

The classic WROOM profile adds `radio.window.v1` and `ble.passive` to hello. The board starts stopped. The logical `wifi_scan_state` remains `MONITOR` during a running session. Status adds `phase` (WIFI, BLE or STOPPED) and `ble_ready`. A transition reports the completed window first and then the new phase. Times are measured at the receiver. The Android chart uses local elapsed time at receipt.

Each non-empty `radio_window` includes v=1, seq, uptime_ms, source (wifi or ble), channel (1–13 for Wi-Fi or 0 for BLE), count (1–256 distinct temporary tokens), peak (−127 to −1 dBm), flags and levels. The 20 integers in levels sum to count. Bin i starts at −120 + 5i dBm with outlying values clamped into the end bins. Only peak strength per token is retained. The board discards the grouping keys after each window. Hash collisions, address rotation and saturation can affect counts. Existing Wi-Fi console observations remain separate.

| Bit value | Evidence |
| --- | --- |
| 1 | Strong name flood or dense cluster |
| 2 | Repeated non-empty decline relative to the last three reference windows on this radio |
| 4 | Repeated Wi-Fi advertisements of the same visible name on distinct IDs with conflicting privacy bits |

A repeated drop needs at least five IDs in every baseline window, at most a third of those counts and a peak at least 15 dB lower twice. Silence, queue loss, saturation, conflicting alerts or a channel switch invalidate this comparison. A privacy bit cannot identify a particular encryption suite. Only one channel is observed. The receiver cannot distinguish a deliberate jammer from other interference.

The client rejects malformed or simulated windows, out-of-order sequence numbers, impossible levels, phase/channel mismatches and windows without fresh monitor status. Stop, disconnect, identity change, restart and channel changes clear the corresponding board history. Clearing the display preserves the last sequence. Each warning lasts up to 12 seconds. Old rows expire after two minutes.

## Serial status

On a CH340 (1a86:7523), Android reads one raw USB packet at a time on the selected input endpoint. A completed idle timeout is normal. Early failures get at most two read retries while the same port is attached. Repeated unchanged monitor status lines are suppressed in the console. Heartbeats continue to update link state. A manual **status** request displays the next report.

The WROOM companion initializes its radio for monitoring. A stopped board with a healthy queue and enough heap may therefore report **NOT_READY** before first use. The console keeps the measured state visible. A diagnostic with a failed queue or low heap still requires attention.

## Updates

Starting with 0.13, **Term → Firmware**, **/firmware** and **Hardware → Open web flasher** launch [the desktop installer](https://n00rzday1-ship-it.github.io/NHSpectrum/). No serial data is attached to the URL. Opening the link requests neither a reset nor a ROM operation. On a phone, use **Copy link**. Open it on a computer in desktop Chrome or Edge and connect the ESP32 to that computer.

**Check HUNTWARE** can read the existing firmware profile before you decide whether to install. The management console remains compatible with 1.0.1. Board activity summaries require 1.1.0. For installation, use a backed-up, compatible classic ESP32 development board with 2 or 4 MiB of flash. The desktop flasher checks its bundled package and requires explicit confirmation before writing. A power loss can leave a board unbootable. A verified transfer cannot establish firmware authenticity or a successful boot.

See the [web flasher documentation](../web/README.md) for packaging, supported hardware and validation.
