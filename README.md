# Vela Map with City Bike

A north-up bike station map for Light Phone III. Explore New York City, Jersey City and Hoboken on a distance grid. This standalone Light SDK tool is not the full Android navigation app. No street basemap, turn-by-turn directions, Miami service, rentals or payments. Independent project, not sponsored by or affiliated with the operator, Light or the Vela Maps project.

Drag or pinch the map, use +/−, or tap a station dot to center it. The ring marks the selected station or closest station to the center. E = electric bikes, C = classic bikes, P = free return docks. A dash means unavailable, not zero. Data refreshes approximately once a minute while visible. Reports older than five minutes lose their counts. Distance is straight-line, not a walking route.

**Locate** requests optional precise location from LightOS. A cross indicates your current position. Without a fresh regional fix, use the map manually; NYC returns to Midtown. The device downloads the [regional public feeds](https://gbfs.citibikenyc.com/gbfs/gbfs.json) directly from gbfs.lyft.com over HTTPS. This exposes ordinary connection metadata such as IP address, not phone coordinates in the query. No accounts, ads, tracking, analytics, location storage or developer backend. Network required. [Data terms](https://citibikenyc.com/data-sharing-policy).

## Build

Use JDK 17 and the Android SDK. In a fresh checkout of [Light SDK 0.4.8](https://github.com/lightphone/light-sdk/tree/18f7a348894666d300b413fdd96f77cf19b5e508), replace the sample `tool/` directory with this repository’s `tool/` directory. Keep the SDK root properties. Run `./gradlew :tool:testDebugUnitTest :tool:assembleDebug :tool:assembleRelease`. For the additional live-feed test, set `VELA_TEST_FEED` to a folder containing recent operator `information.json` and `status.json` snapshots. Do not commit them. Release output is unsigned; Light handles production signing.

License: MIT. SDK scaffolding by The Light Phone. Operator data is not distributed with the source.
