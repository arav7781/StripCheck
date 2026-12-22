#!/usr/bin/env bash
# Installs the built APKs on the running emulator and runs one share of the device tests.
# Usage: device_tests.sh <part> <parts>
set -uo pipefail
out=device-out
mkdir -p "$out"
adb install -r "$(find apks -name 'app-debug.apk')" || exit 1
adb install -r "$(find apks -name 'app-debug-androidTest.apk')" || exit 1
adb logcat -c
adb shell am instrument -w -r -e notAnnotation com.stripcheck.app.Recording -e numShards "$2" -e shardIndex "$1" \
    com.stripcheck.app.test/com.stripcheck.app.TestRunner | tee "$out/result.txt"
adb logcat -d -s StripCheck AndroidRuntime TestRunner System.out > "$out/logcat.txt"
adb root > /dev/null && adb wait-for-device
adb pull /sdcard/Android/data/com.stripcheck.app/files/shots "$out" 2>/dev/null
# "am instrument" exits with 0 even when tests fail.
grep -q '^OK (' "$out/result.txt"
