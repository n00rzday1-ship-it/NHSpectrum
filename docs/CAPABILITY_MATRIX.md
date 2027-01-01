# Runtime capabilities

Read this table as an implementation inventory. Field validation is tracked in the [engineering review](FIELD_REVIEW.md). Device availability, permission, driver match and a successful measurement are distinct states.

| Source | Available | Limits |
| --- | --- | --- |
| Android Wi-Fi | Advertised security, RSSI, primary frequency, band, channel, standard, center frequencies and width when reported | Throttled by Android. Unknown security stays unknown. Channel history does not measure continuous RF power. |
| Android BLE | Legacy advertisements and supported extended advertisements, RSSI, advertised power, service UUIDs and company identifiers | No arbitrary packet capture. An identifier does not verify a device model. Raw manufacturer payloads are omitted. |
| Signal beep | One selected Wi-Fi, BLE, cellular or Remote ID reading. Media volume, age limits and a shared mute control | Timing follows measured signal strength. Updates depend on Android and do not establish proximity or direction. |
| Paired accessories | Android bond list with Classic, dual or BLE type where available. Opt-in locator with 20 smoothed readings, a trend and a shared mute setting | A pairing can be stale. Classic discovery and pairing run in Android settings. No sound without a fresh BLE reading. |
| Remote ID hints | BLE frame category and RSSI, including supported message packs | Unverified subset of BLE. No aircraft or operator position, aircraft count or identity claim. |
| Modem | Serving and neighbor GSM, WCDMA, TD-SCDMA, LTE, NR and legacy CDMA observations, including SIM-free phones when the modem supplies them. Per-subscription refresh with phone permission. Android 11+ signal-only fallback | Enabled on new installs. Requires precise location. Missing SIMs, rate limits and modem policy can limit data. No tower positions or complete network census. |
| Radar | Live strength, age, advertised name and service hints, saved totals above live **Now** counts, radio warnings and a separate arrow for a manual destination | Phone RSSI cannot establish a radio bearing. Icon angles are layout slots. A Remote ID hint cannot confirm an aircraft. |
| Combined activity | Wi-Fi and BLE histories by receiver and strength, matching red warnings, possible name floods, drops and conflicting Wi-Fi security | Coincidence only. No automatic attribution, calibrated RF power, direction or proof of jamming. |
| WROOM 1.1.0 | Passive windows of 6 s Wi-Fi and 3 s BLE. Aggregate histograms, flags and current phase. | One fixed Wi-Fi channel. BLE intervals leave a Wi-Fi coverage gap. Up to 256 distinct tokens per board window. No BLE identities in USB messages. |
| Scan log | Session and saved totals, temporary labels, advertised Wi-Fi security and two aggregate CSV formats | Current rows expire. Individual identifiers and positions stay out of these files. |
| GNSS | Phone fix, route and satellite status when supplied | Receiver accuracy is an estimate. No imagery or external correction source. |
| ESP32-WROOM-32 | V1 serial profile, diagnostics, status and an external link to the desktop updater | Updates use the desktop website. Only classic ESP32 with 2 or 4 MiB. Physical testing pending. |
| ESP32-S3 | Recognized companion profile and console | Separate legacy sketch. No Android flashing. No BLE or calibrated spectrum support claimed. |
| Passive ESP32 event history | Deauth and disassociation counts by second and channel, peak RSSI, deauth rate and queue drops | Includes only received v1 management events. No SDR samples, lab frames or claims about other channels. |
| Other USB | Device inventory, USB permission and serial driver status | TP-Link, Alfa and other adapter branding never implies driver support. No USB Wi-Fi or SDR data driver is included. |
| Local guide | Built-in explanations and optional local LiteRT-LM inference | Requires a compatible user-supplied model for AI. No background inference service or network fallback. |

Radar and route summaries use Android observations. Radar can also flag a burst of deauthentication frames from a connected board. Detailed USB data stays in Hardware and Term. Device uptime does not establish an absolute time or align observations to the phone's GPS clock. Firmware simulations never enter the phone measurement history.
