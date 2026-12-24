#!/usr/bin/env bash
# Fast emulator smoke test. Avoid UIAutomator tree dumps: they are extremely slow
# under GitHub-hosted TCG emulation and can stall for minutes per interaction.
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

# Launch the actual app entry point and require Android to report success.
START_OUTPUT=$(adb shell am start -W -n "$PKG/id.shinlaunch.MainActivity" 2>&1) || {
  printf '%s\n' "$START_OUTPUT" | tee -a "$NOTES"
  fail "MainActivity could not be launched"
}
printf '%s\n' "$START_OUTPUT" | tee -a "$NOTES"
printf '%s' "$START_OUTPUT" | grep -q 'Status: ok' || fail "Activity launch did not return Status: ok"

# Give Compose a short, bounded period to render, then verify the app process.
sleep 8
PID=$(adb shell pidof "$PKG" | tr -d '\r' || true)
[ -n "$PID" ] || fail "ShinOS process is not running after launch"
log "app process: $PID"

# Capture one real screen for review without expensive UIAutomator hierarchy dumps.
adb exec-out screencap -p > "$OUT/home.png"
[ -s "$OUT/home.png" ] || fail "Home screenshot is empty"
log "screenshot: home.png"

adb logcat -d -t 500 > "$OUT/logcat_full.txt" 2>&1
if grep -qE 'FATAL EXCEPTION|Process: id\.shinlaunch' "$OUT/logcat_full.txt"; then
  grep -E -A 12 'FATAL EXCEPTION|Process: id\.shinlaunch' "$OUT/logcat_full.txt" | tail -80 > "$OUT/logcat_app.txt"
  fail "Fatal app crash detected; see logcat_app.txt"
fi

log "PASS: ShinOS installed, MainActivity launched, process stayed alive, and screenshot captured."
