#!/usr/bin/env bash
# Installs the built APKs on the running emulator and runs one share of the device tests.
# Usage: device_tests.sh <part> <parts>
set -uo pipefail
out=device-out
mkdir -p "$out"
adb install -r "$(find apks -name 'app-debug.apk')" || exit 1
adb install -r "$(find apks -name 'app-debug-androidTest.apk')" || exit 1
adb logcat -c
adb root > /dev/null && adb wait-for-device
# A test that hangs would use up the job's time without a word. After two silent minutes, save what the app's threads are doing and end it.
touch "$out/result.txt"
(
    while sleep 10; do
        [ $(($(date +%s) - $(stat -c %Y "$out/result.txt"))) -lt 120 ] && continue
        adb shell 'kill -3 $(pidof com.stripcheck.app)'; sleep 5
        adb shell 'cat /data/anr/trace_*' > "$out/hang.txt"
        adb exec-out screencap -p > "$out/hang.png"
        adb shell am force-stop com.stripcheck.app
        break
    done
) &
watchdog=$!
adb shell am instrument -w -r -e notAnnotation com.stripcheck.app.Recording -e numShards "$2" -e shardIndex "$1" \
    com.stripcheck.app.test/com.stripcheck.app.TestRunner | tee "$out/result.txt"
kill $watchdog 2> /dev/null
adb logcat -d -s StripCheck AndroidRuntime TestRunner System.out > "$out/logcat.txt"
adb pull /sdcard/Android/data/com.stripcheck.app/files/shots "$out" 2>/dev/null
# "am instrument" exits with 0 even when tests fail.
grep -q '^OK (' "$out/result.txt"
