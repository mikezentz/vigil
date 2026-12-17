# Vigil

Situational awareness for field use, in two parts:

- [`app/`](app/) — the Vigil Android app (Kotlin / Compose). It gathers weather, alert, hazard and lightning data from open public feeds and serves a compact summary to the watch over a local phone-only bridge.
- [`watchface/`](watchface/) — the Vigil Tactical watch face for Garmin fēnix 8 (Connect IQ / Monkey C). It reads the phone bridge and the watch's own sensors.

- [`builds/`](builds/) — the latest built files: the watch face package (`VigilTactical.iq`), a sideload build for the fēnix 8 Solar 51mm (`.prg`) and the phone app (`vigil-app-debug.apk`, a debug build).

Each folder has its own README with build instructions.
