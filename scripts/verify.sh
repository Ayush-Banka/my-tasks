#!/bin/sh
# Every check, in order, stopping at the first failure. Runs offline unless ONLINE=1, which also checks
# the libraries for known security advisories.   Usage: scripts/verify.sh
set -eu
cd "$(dirname "$0")/.."
. scripts/env.sh
MODE="--offline"
[ "${ONLINE:-0}" = "1" ] && MODE=""
step() { printf '\n== %s\n' "$1"; }

step "Source checks (formatting, logging, secrets, unfinished work)"
python3 scripts/check-source.py

step "Rules, storage and duplicate tests, with coverage"
./gradlew $MODE --console=plain -q :core:test :core:jacocoTestReport
python3 scripts/summary.py core

step "Screen and end-to-end tests"
./gradlew $MODE --console=plain -q :screens:test
python3 scripts/summary.py screens

step "Android checks and release build"
./gradlew $MODE --console=plain -q :app:lintRelease :app:assembleRelease

step "Everything core calls exists on Android 10"
python3 scripts/check-android-calls.py

step "Contents of the app file"
python3 scripts/check-apk.py

if [ "${ONLINE:-0}" = "1" ]; then
  step "Security advisories"
  python3 scripts/check-advisories.py
fi
printf '\nAll checks passed.\n'
