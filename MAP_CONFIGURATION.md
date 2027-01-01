# Receiver map

The map uses osmdroid 6.1.20 and OpenStreetMap raster tiles. The map view is created on demand. Recording or viewing Radar with a pin keeps GPS active in the foreground. The hidden map pauses online tile loading. Leaving the app stops recording. The satellite view reports receiver GNSS data. It does not provide satellite imagery.

## Nearby readings

The tip of the green hand pin marks the latest phone fix. When its reported accuracy is 25 m or better, grouped Wi-Fi, BLE, serving cell and Remote ID icons are attached to the pin. They include only samples within five seconds of the fix. The bottom counts can be higher because they use the longer Radar display window. Tap an icon to inspect the count and peak received strength. Choose **My accessory** for your own paired BLE accessory. Icon positions only separate the labels. Every group refers to the same receiver position.

The scan log includes identified neighbors and appears in Map and Settings. **Clear route** deletes the saved walk separately.

## Position and route

- Wait for a precise GPS fix no older than ten seconds and with reported accuracy of 25 metres or better. A stale fix loses its live marker. Accuracy is the device estimate.
- Pan to pause camera following and tap the floating **Current location** crosshair above the controls to return to your phone and resume following. The button also requests access or opens system location settings when needed. The initial viewport is a regional overview until a fix is available.
- The recorder rejects invalid coordinates, stationary wander and implausible jumps. It keeps up to 20,000 accepted fixes. Start saves the first accepted fix immediately. The second accepted fix draws the first solid red segment. The map renders the saved path, with a white border, a red starting dot and small colored rings for samples among the last 80 points. Tap a ring to inspect counts and available peak strengths.
- The phone requests a GPS update every half second. The provider controls actual timing. A short step can be accepted early when accuracy and speed uncertainty support it. A translucent tip shows the latest small displacement while the recorder waits for enough movement. Only accepted vertices affect exports and distance.
- A count marker represents a receiver sample. A missing marker can mean there was no fresh sample. The counts cannot establish a transmitter's location, presence throughout the interval or exact device density.
- **GeoJSON** writes geographic features after recording stops. A lone fix exports as a Point. A route needs at least two vertices. The saved route includes sensitive coordinates.

## Destination and survey

Hold a spot on the map until the red pin appears, or pan the map and tap **Pin center**. A drag or a second finger cancels a pending hold. Pinning pauses camera follow so the selected area stays in view. **Unpin** removes it. The red dashed line connects a fresh phone fix to the pin. The solid red line follows recorded fixes. The guide gives straight-line distance and bearing. It has no information about roads, barriers or safe travel. On Radar, hold the phone flat. The arrow uses the phone’s rotation vector with magnetic declination correction. Poor sensor accuracy, a stale GPS fix or arrival within the reported GPS uncertainty hides the arrow. The pin stays out of exports.

Leave foreground scanning enabled to include aggregate measurements. **Start wardriving** begins a session. After stopping, **JSON** exports the `nhspectrum.receiver.v2` format. The top level includes total distance in metres and a `fixes` array. Each fix includes latitude and longitude in degrees, estimated accuracy in metres and its Unix time in milliseconds. Speed and speed uncertainty are in metres per second when available.

The `signals` object contains recent Wi-Fi, BLE and cell counts and available peak dBm values. Remote ID hints are a subset of BLE, so adding the hints to the total would double-count them. A null sample means the phone had no fresh readings within five seconds. A zero count can also reflect a disabled source. JSON and GeoJSON include the phone’s precise location. Neither export stores network names or individual radio addresses.

The map rebuilds from the saved vertices after skipped updates or a tab change. The recorder saves checkpoints asynchronously and queues a final save on stop. An abrupt process exit can lose recent points. At the 20,000-fix limit, the recorder retains every other vertex in the older half, the start and all recent vertices. Total distance still covers the full recording.

## Map access

The tile cache lives in app-private storage. Tile loading and cache reuse are automatic. The visible map can request the area you view from OpenStreetMap. A first visit offline can show an empty map. There is no bulk download or imagery layer. See the [OpenStreetMap tile policy](https://operations.osmfoundation.org/policies/tiles/).

Independent comparison with surveyed reference points, imagery alignment and sustained GPS tests on physical receivers remain open. Consult the [release checks](docs/FIELD_REVIEW.md).
