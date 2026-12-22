#!/usr/bin/env bash
# Installs the built APKs on the running emulator and runs one share of the device tests.
# Usage: device_tests.sh <part> <parts>
set -uo pipefail
out=device-out
mkdir -p "$out"
adb install -r "$(find apks -name 'app-debug.apk')" || exit 1
adb install -r "$(find apks -name 'app-debug-androidTest.apk')" || exit 1
# The emulator's own apps sometimes stop answering while it starts. Their messages must not cover StripCheck.
adb shell settings put global hide_error_dialogs 1
adb logcat -c
adb root > /dev/null && adb wait-for-device
# Sometimes the emulator stops answering. After two silent minutes, note the state of machine and app, and give up on this run.
touch "$out/result.txt"
(
    while sleep 10; do
        [ $(($(date +%s) - $(stat -c %Y "$out/result.txt"))) -lt 120 ] && continue
        { df -h /; free -m; top -b -n 1 | head -20; } > "$out/stalled.txt"
        timeout 20 adb shell 'kill -3 $(pidof com.stripcheck.app); sleep 3; cat /data/anr/trace_*' > "$out/threads.txt"
        pkill -f "am instrument"
        break
    done
) &
watchdog=$!
adb shell am instrument -w -r -e notAnnotation com.stripcheck.app.Recording -e numShards "$2" -e shardIndex "$1" \
    com.stripcheck.app.test/com.stripcheck.app.TestRunner | tee "$out/result.txt"
kill $watchdog 2> /dev/null
timeout 30 adb logcat -d -s StripCheck AndroidRuntime TestRunner System.out > "$out/logcat.txt"
timeout 60 adb pull /sdcard/Android/data/com.stripcheck.app/files/shots "$out" 2>/dev/null
# "am instrument" exits with 0 even when tests fail.
grep -q '^OK (' "$out/result.txt"
