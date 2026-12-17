# Working in this repo

## Always ship the latest builds

Every change to `app/` or `watchface/` must end with fresh builds copied into `builds/`,
committed and pushed together with the source:

- `builds/VigilTactical.iq` — watch face store/beta package (all fēnix 8 models)
- `builds/VigilTactical-fenix8solar51mm.prg` — watch face sideload build (fēnix 8 Solar 51mm)
- `builds/vigil-app-debug.apk` — phone app (debug build)

File names stay the same so each commit replaces the previous build.

## Build and test commands

Watch face (from `watchface/`; needs the Connect IQ SDK and a developer key):

```sh
SDK="$(ls -d ~/.Garmin/ConnectIQ/Sdks/connectiq-sdk-lin-* | tail -1)/bin"
KEY=~/.Garmin/ConnectIQ/developer_key.der
"$SDK/monkeyc" -f monkey.jungle -d fenix8solar51mm -o bin/VigilTactical.prg -y "$KEY" -r -w
"$SDK/monkeyc" -e -f monkey.jungle -o bin/VigilTactical.iq -y "$KEY" -r -w
# unit tests (simulator must be running)
python3 tools/gen_vector_tests.py
"$SDK/monkeyc" -f monkey-debug.jungle -d fenix8solar51mm -o bin/VigilTest.prg -y "$KEY" -t -w
"$SDK/monkeydo" bin/VigilTest.prg fenix8solar51mm -t
```

Phone app (from `app/`; needs a full JDK 21, `local.properties` and `debug.keystore`):

```sh
JAVA_HOME=/path/to/jdk21 ./gradlew :app:testDebugUnitTest :app:assembleDebug --console=plain
```

## Conventions

- Commits are authored as the repo owner, with no tool or bot trailers.
- Bump `watchface/manifest.xml` `version` for every watch face change.
- The weather outlook has a reference implementation (`watchface/tools/forecast_ref.py`);
  change it first, regenerate `forecast_vectors.json`, then make the watch code match.
- Simulator testing must not send clicks or keystrokes; use `watchface/tools/shoot.sh`.
