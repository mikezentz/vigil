# Vigil Tactical — Garmin fēnix 8 Watch Face (Connect IQ)

A private, zero-cloud Garmin Connect IQ watch face built for all **Garmin fēnix 8** models (`fenix843mm`, `fenix847mm` 47/51mm AMOLED, `fenix8solar47mm`, `fenix8solar51mm`).

## How It Works (100% Local Phone-to-Watch, Zero Google / Cloud)
1. In the **Vigil** Android app, go to **Settings → Garmin Fenix 8 Watch Face & Bridge** and turn on **Local Phone-to-Watch Bridge**.
   - Vigil opens a strictly local read-only loopback server on `http://127.0.0.1:8765/vigil.json` (never exposed to Wi-Fi or the internet).
   - Tip: Enable **Persistent Status Notification** in Vigil Settings if you want the bridge to stay active while your phone screen is locked.
2. Every 5 minutes (configurable up to 60 min in Connect IQ settings), this watch face runs a Connect IQ background temporal event that pulls `http://127.0.0.1:8765/vigil.json` through Garmin Connect Mobile on your Android phone.
3. Displays:
   - **270° Threat Posture Arc** & numeric Vigil Risk Score (`0–100`) colored by severity
   - **BLE Counter-Tracking Alert** override whenever Vigil detects a suspected tracker
   - **GPS Coordinates / Active Sector** line — watch's own last GPS fix when it's the newest, else the phone's sector/coords
   - **Temperature**, **Wind / Gusts**, **US AQI** (or watch barometer pressure when AQI is unavailable)
   - **Urgent Lightning Strike** ticker override (strike within 10 mi in the last 30 min); otherwise the row cycles every 5 seconds through the **Top Active Alert** (when Moderate+), the **6-Hour Weather Outlook** (up to three lines such as `Heavy snow in 3hrs`, `Freezing in 4hrs`, `Wind increasing`) and the **Next Sunrise / Sunset Countdown** computed on-watch
   - **Weather Outlook** runs on the watch: station pressure, its 3-hour change and elevation come from the watch; air temperature, dew point, wind, cloud, precipitation, 24-hour history and hourly weather codes come from the phone. It keeps using the last phone data until new data arrives. The chance of rain or snow in the next 6 hours comes from one general formula (no location, wind-direction or calendar terms) fitted to dry hours at 30 places worldwide and checked on 12 others; precipitation is predicted at a 24% chance or more. Sky lines (`Cloudy`, `Clouds in 3hrs`, `Clearing in 4hrs`) use the phone's hourly cloud forecast averaged over neighbouring hours; without it the sky is shown as it is now, with no change predicted
   - **Footer**: watch elevation + 3-hour barometric pressure change; sync status shown after 60 minutes without a successful sync or when the phone's own data is over 60 minutes old
   - **Fenix 8 AMOLED Burn-In Safe AOD** sleep screen (`onEnterSleep`)
   - **Watch-sourced rows**: time/date, battery, heart rate, elevation, baro trend, pressure, coordinates, sunrise/sunset
   - **Phone-sourced rows**: temperature, wind, AQI, alerts, score, lightning, BLE tracker

## Build & Sideload to Your fēnix 8
1. Install the free **Garmin Connect IQ SDK Manager** and the **Monkey C** VS Code extension (`garmin.monkey-c`).
2. Generate a Developer Key (`Monkey C: Generate a Developer Key`) in VS Code if you haven't already.
3. Open this `watchface` folder in VS Code.
4. Press `Ctrl+Shift+P` → **`Monkey C: Build for Device`** and pick your exact fēnix 8 model:
   - **fēnix 8 AMOLED 47mm or 51mm**: `fenix847mm`
   - **fēnix 8 AMOLED 43mm**: `fenix843mm`
   - **fēnix 8 Solar 47mm**: `fenix8solar47mm`
   - **fēnix 8 Solar 51mm**: `fenix8solar51mm`
5. Connect your fēnix 8 via USB and copy the generated `.prg` file from `bin/` into your watch's `GARMIN/APPS/` folder (or test live in the Connect IQ Simulator with `F5`).

## Testing
- `tools/forecast_ref.py` is the reference implementation of the weather outlook; `tools/forecast_vectors.json` holds its test cases.
- `python3 tools/gen_vector_tests.py` turns those cases into Connect IQ unit tests. Build them with `monkeyc -f monkey-debug.jungle -t ...` and run with `monkeydo <prg> <device> -t`.
- `tools/shoot.sh <name> '<fixture json>' [frames]` builds the debug variant with a canned phone payload and sensor values (`resources-debug/fixture/fixture.json`), loads it in the simulator and saves screenshots. Release builds (`monkey.jungle`) contain none of this.
