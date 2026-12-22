#!/usr/bin/env bash
# Installs the built APKs on the running emulator and runs one share of the device tests.
# Usage: device_tests.sh <part> <parts>
# The emulator itself sometimes crashes on GitHub's machines. Run again on a new one, this carries on with the tests that have not passed yet.
set -uo pipefail
out=device-out
mkdir -p "$out"
touch "$out/passed.txt"
result="$out/result-$(ls "$out" | grep -c '^result').txt"
adb install -r "$(find apks -name 'app-debug.apk')" || exit 1
adb install -r "$(find apks -name 'app-debug-androidTest.apk')" || exit 1
# The emulator's own apps sometimes stop answering while it starts. Their messages must not cover StripCheck.
adb shell settings put global hide_error_dialogs 1
adb logcat -c
adb root > /dev/null && adb wait-for-device
touch "$result"
# On a busy machine the emulator says "System UI isn't responding". It covers the pictures, so its "Wait" is tapped (1080 x 2400 screen).
patience() { timeout 20 adb shell dumpsys window windows | grep -q "Application Not Responding" && adb shell input tap 300 1368; }
for _ in 1 2 3; do patience; sleep 5; done
(
    # After four silent minutes, note what the app is doing and give up on this run.
    while sleep 10; do
        patience
        [ $(($(date +%s) - $(stat -c %Y "$result"))) -lt 240 ] && continue
        timeout 20 adb shell 'kill -3 $(pidof com.stripcheck.app); sleep 3; cat /data/anr/trace_*' > "$out/threads.txt"
        pkill -f "am instrument"
        break
    done
) &
watchdog=$!
done_before=$(paste -sd, "$out/passed.txt")
adb shell am instrument -w -r -e notAnnotation com.stripcheck.app.Recording -e numShards "$2" -e shardIndex "$1" \
    ${done_before:+-e notClass "$done_before"} com.stripcheck.app.test/com.stripcheck.app.TestRunner | tee "$result"
kill $watchdog 2> /dev/null
tr -d '\r' < "$result" | awk '
    /^INSTRUMENTATION_STATUS: class=/ { sub(/.*class=/, ""); class = $0 }
    /^INSTRUMENTATION_STATUS: test=/ { sub(/.*test=/, ""); test = $0 }
    /^INSTRUMENTATION_STATUS_CODE: 0$/ { print class "#" test }' >> "$out/passed.txt"
timeout 30 adb logcat -d -s StripCheck AndroidRuntime TestRunner System.out >> "$out/logcat.txt"
timeout 30 adb logcat -d -b crash >> "$out/crash.txt"
timeout 60 adb pull /sdcard/Android/data/com.stripcheck.app/files/shots "$out" 2> /dev/null
# "am instrument" exits with 0 even when tests fail.
if grep -q '^OK (' "$result"; then exit 0; fi
{ df -h /; free -m; top -b -n 1 | head -15; sudo dmesg | tail -25; } > "$out/machine-$(basename "$result")"
exit 1
