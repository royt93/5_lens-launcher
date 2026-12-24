#!/usr/bin/env bash
# Cold-start smoke on the owner's Pixel only. Never installs, uninstalls or clears data.
# Exit 0 = ok, 2 = Pixel absent, 3 = a fullscreen ad is on top (stop and look), 4 = crash or ANR.
set -euo pipefail

PIXEL=2B051FDH3006MU
PKG=com.mckimquyen.lenslauncher
OUT=${1:-/tmp/pixel-smoke-$(date +%Y%m%d-%H%M%S)}
adb_() { adb -s "$PIXEL" "$@"; }

adb devices | grep -q "^$PIXEL[[:space:]]*device" || { echo "Pixel $PIXEL not attached"; exit 2; }
mkdir -p "$OUT"
adb_ logcat -c
adb_ shell am force-stop "$PKG"
adb_ shell am start -W -n "$PKG/com.mckimquyen.ui.ActSettings" | tee "$OUT/launch.log" | grep -E 'Status|TotalTime'
sleep 5
top=$(adb_ shell dumpsys activity activities | grep topResumedActivity | head -1)
echo "$top" | tee "$OUT/top.log"
adb_ exec-out screencap -p > "$OUT/screen.png"
crashes=$(adb_ logcat -b crash -d | grep -c "$PKG" || true)
fatal=$(adb_ logcat -d | grep -c 'FATAL EXCEPTION' || true)
echo "crash=$crashes fatal=$fatal out=$OUT"
[ "$crashes" -eq 0 ] && [ "$fatal" -eq 0 ] || exit 4
if echo "$top" | grep -q 'gms.ads.AdActivity'; then echo "AD ON TOP: see $OUT/screen.png"; exit 3; fi
