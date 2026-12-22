#!/bin/sh
# Installs the debug copy on a phone connected by USB, opens it, closes it, reopens it and looks for crashes.
# The debug copy keeps its own data and does not touch the real app. Saves two screenshots.
set -eu
cd "$(dirname "$0")/.."
. scripts/env.sh
ADB="$ANDROID_HOME/platform-tools/adb"
APP=app.tidytasks.debug
OUT=app/build/phone-check
[ "$("$ADB" devices | grep -c 'device$')" = "1" ] || { echo "Connect one phone by USB with USB debugging allowed, then try again."; exit 1; }
mkdir -p "$OUT"
./gradlew --offline --console=plain -q :app:installDebug
"$ADB" logcat -c
for run in first second; do
  "$ADB" shell am start -W -n "$APP/app.tidytasks.MainActivity" | grep -E 'Status|TotalTime'
  sleep 3
  "$ADB" shell pidof "$APP" > /dev/null || { "$ADB" logcat -d -b crash | tail -40; echo "FAILED: the app is not running ($run start)"; exit 1; }
  "$ADB" exec-out screencap -p > "$OUT/$run-start.png"
  "$ADB" shell am force-stop "$APP"
done
if "$ADB" logcat -d -b crash | grep -q "$APP"; then "$ADB" logcat -d -b crash | tail -40; echo "FAILED: a crash was logged"; exit 1; fi
echo "Opened, closed and reopened without a crash. Screenshots: $OUT"
