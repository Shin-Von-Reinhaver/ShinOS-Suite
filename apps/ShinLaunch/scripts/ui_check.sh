#!/usr/bin/env bash
# Fast emulator smoke test. Avoid UIAutomator tree dumps under slow TCG emulation.
set -euo pipefail
OUT=/tmp/shots
mkdir -p "$OUT"
PKG=id.shinlaunch
APK=$(find app/build/outputs/apk/debug -maxdepth 1 -name '*.apk' -print -quit)
NOTES="$OUT/notes.txt"
: > "$NOTES"
log() { printf '%s\n' "$*" | tee -a "$NOTES"; }
fail() { log "FAIL: $*"; exit 1; }

log "device: $(adb shell getprop ro.build.version.release) (API $(adb shell getprop ro.build.version.sdk))"
log "screen: $(adb shell wm size | tr -d '\r')"
[ -n "$APK" ] || fail "Debug APK not found"
adb install -r "$APK" | tee -a "$NOTES"
adb logcat -c

# Do not use am start -W: on the hosted TCG emulator Android can report a
# false timeout while the app is still performing its first Compose startup.
adb shell am start -n "$PKG/id.shinlaunch.MainActivity" 2>&1 | tee -a "$NOTES"

# Wait up to 120 seconds for the app process, checking for an actual crash.
PID=""
for attempt in $(seq 1 24); do
  PID=$(adb shell pidof "$PKG" | tr -d '\r' || true)
  if [ -n "$PID" ]; then
    break
  fi
  if adb logcat -d -t 300 | grep -qE 'FATAL EXCEPTION|Process: id\.shinlaunch'; then
    adb logcat -d -t 500 > "$OUT/logcat_full.txt" 2>&1
    grep -E -A 12 'FATAL EXCEPTION|Process: id\.shinlaunch' "$OUT/logcat_full.txt" | tail -80 > "$OUT/logcat_app.txt" || true
    fail "Fatal app crash detected during startup; see logcat_app.txt"
  fi
  sleep 5
done
[ -n "$PID" ] || fail "ShinOS process did not appear within 120 seconds"
log "app process: $PID"
sleep 8

adb exec-out screencap -p > "$OUT/home.png"
[ -s "$OUT/home.png" ] || fail "Home screenshot is empty"
log "screenshot: home.png"
adb logcat -d -t 500 > "$OUT/logcat_full.txt" 2>&1
if grep -qE 'FATAL EXCEPTION|Process: id\.shinlaunch' "$OUT/logcat_full.txt"; then
  grep -E -A 12 'FATAL EXCEPTION|Process: id\.shinlaunch' "$OUT/logcat_full.txt" | tail -80 > "$OUT/logcat_app.txt"
  fail "Fatal app crash detected; see logcat_app.txt"
fi
log "PASS: ShinOS installed, MainActivity launched, process stayed alive, and screenshot captured."
