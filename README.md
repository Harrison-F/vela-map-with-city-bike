# Vela Map with Bike Share

Explore bike share around the world on Light Phone III using [CityBikes](https://citybik.es/) ([API](https://docs.citybik.es/api/)). Cities opens a country and network list. Locate uses the nearest network center within 80 km when a fresh fix is available. For overlapping networks choose manually. Without GPS the map starts in Midtown Manhattan. Pan, pinch, zoom or tap a point. The grid is north-up, with straight-line distances, not streets, routes, rentals or payments.

E = electric bikes, C = classic bikes, B = total when no breakdown is supplied, P = free return docks. A dash means unknown, not zero. Counts older than five minutes are hidden. Refreshes about once a minute while visible. Coverage, station status and availability depend on the provider. The directory includes systems without usable bike data. Mobile bike positions are shown when reported; scooters are excluded.

The phone requests the directory and selected network from api.citybik.es. CityBikes sees ordinary connection information and the network selected, which can reveal the general area. GPS coordinates stay on device. No accounts, developer server, analytics, ads or location history. Internet required. Independent project, not affiliated with Light, Vela Maps or bike operators.

## Build

Use JDK 17 and the Android SDK. In a fresh checkout of [Light SDK 0.4.8](https://github.com/lightphone/light-sdk/tree/18f7a348894666d300b413fdd96f77cf19b5e508), replace the sample `tool/` directory with this repository’s `tool/` directory. Keep the SDK root properties. Run `./gradlew :tool:testDebugUnitTest :tool:assembleDebug :tool:assembleRelease`. Set `VELA_NETWORK_TEST=yes` to exercise current feeds. Light signs production builds.

MIT license for code only. SDK scaffolding by The Light Phone. No operator data bundled.
