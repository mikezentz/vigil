#!/bin/bash
# Build the debug watch face with a fixture, load it in a freshly started simulator
# and capture the screen several times, 5 s apart (the ticker row rotates every 5 s).
# No clicks or keystrokes are sent to the simulator.
#
#   tools/shoot.sh <name> '<fixture json>' [frames] [device]
#
# Writes /tmp/vigil-shots/<name>-1.png ... <name>-<frames>.png (cropped to the lower rows).
set -e
cd "$(dirname "$0")/.."
NAME="$1"; FIXTURE="$2"; FRAMES="${3:-2}"; DEVICE="${4:-fenix8solar51mm}"
export DISPLAY="${DISPLAY:-:0}"
SDK="$(ls -d "$HOME"/.Garmin/ConnectIQ/Sdks/connectiq-sdk-lin-* | tail -1)/bin"
KEY="$HOME/.Garmin/ConnectIQ/developer_key.der"
mkdir -p /tmp/vigil-shots resources-debug/fixture
printf '%s\n' "$FIXTURE" > resources-debug/fixture/fixture.json
"$SDK/monkeyc" -f monkey-debug.jungle -d "$DEVICE" -o bin/VigilDebug.prg -y "$KEY" -w 2>&1 \
    | grep -v 'launcher icon' | grep -Ev '^$' | tail -3
# A simulator that has had a push interrupted stops accepting new ones, so start clean.
pkill -x simulator 2>/dev/null || true
sleep 2
# Drop the simulator's copies of earlier builds so it cannot relaunch a stale one.
rm -f /tmp/com.garmin.connectiq/GARMIN/APPS/MEDIA/*.PRG
(cd "$SDK" && GDK_BACKEND=x11 exec setsid nohup ./simulator) > /tmp/vigil-shots/simulator.log 2>&1 < /dev/null &
sleep 8
setsid timeout 90 "$SDK/monkeydo" bin/VigilDebug.prg "$DEVICE" > /tmp/vigil-shots/monkeydo.log 2>&1 < /dev/null &
# Wait until the simulator has actually received this build, then let it start.
PUSHED=""
for _ in $(seq 1 60); do
    for f in /tmp/com.garmin.connectiq/GARMIN/APPS/MEDIA/*.PRG; do
        # The simulator re-encodes the file, so match on "newer than the build, same size".
        if [ -f "$f" ] && [ "$f" -nt bin/VigilDebug.prg ] \
            && [ "$(stat -c %s "$f")" = "$(stat -c %s bin/VigilDebug.prg)" ]; then PUSHED=1; fi
    done
    [ -n "$PUSHED" ] && break
    sleep 1
done
if [ -z "$PUSHED" ]; then
    echo "simulator never received the build" >&2
    exit 1
fi
sleep "${SHOOT_WAIT:-8}"
WIN=$(xwininfo -root -tree | grep '"CIQ Simulator' | grep '("simulator"' | awk '{print $1}' | head -1)
if [ -z "$WIN" ]; then
    echo "simulator window not found" >&2
    exit 1
fi
for frame in $(seq 1 "$FRAMES"); do
    import -window "$WIN" "/tmp/vigil-shots/$NAME-raw.png"
    convert "/tmp/vigil-shots/$NAME-raw.png" -crop 250x120+103+180 +repage \
        "/tmp/vigil-shots/$NAME-top.png"
    convert "/tmp/vigil-shots/$NAME-raw.png" -crop 250x66+103+330 +repage \
        "/tmp/vigil-shots/$NAME-$frame.png"
    [ "$frame" != "$FRAMES" ] && sleep 5
done
rm -f "/tmp/vigil-shots/$NAME-raw.png"
echo "shot $NAME x$FRAMES"
