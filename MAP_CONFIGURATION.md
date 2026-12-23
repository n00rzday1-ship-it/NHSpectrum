# Receiver map

The map uses osmdroid 6.1.20 and OpenStreetMap raster tiles. The map view is created on demand. Leaving the tab while recording preserves the phone GPS subscription and prevents new tile downloads. Leaving the app stops recording. The satellite view reports receiver GNSS data. It does not provide satellite imagery.

## Position and route

- Wait for a precise GPS fix no older than ten seconds and with reported accuracy of 25 metres or better. A stale fix loses its live marker. Accuracy is the device estimate.
- Pan to pause camera following and use **Recenter** to restore it. The initial viewport is a regional overview until a fix is available.
- The recorder rejects invalid coordinates, stationary wander and implausible jumps. It keeps up to 20,000 accepted fixes. The map shows the latest 5,000 route vertices and up to 80 recent count markers.
- A count marker represents a receiver sample. Its size follows the total recent readings. A missing marker can mean there was no fresh sample. The counts cannot establish a transmitter's location, presence throughout the interval or exact device density.
- **Export** writes GeoJSON after recording stops. A lone fix exports as a Point. A route needs at least two vertices. The saved route includes sensitive coordinates.

## Map access

The tile cache lives in app-private storage. **More → Settings → Use cached map tiles only** disables network loading. A first visit offline can show an empty map. There is no bulk download or imagery layer. See the [OpenStreetMap tile policy](https://operations.osmfoundation.org/policies/tiles/).

Independent comparison with surveyed reference points, imagery alignment and sustained GPS tests on physical receivers remain open. Consult the [release checks](docs/FIELD_REVIEW.md).
