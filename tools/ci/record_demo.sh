#!/usr/bin/env bash
# Films one walk of DemoVideo on the running emulator. Leaves demo-1.mp4, demo-2.mp4, marks.txt and the walk's pictures in device-out.
# Usage: record_demo.sh [how much slower] [film|sayItBack|page]
set -uo pipefail
out=device-out
slow=${1:-3}
walk=${2:-film}
files=/sdcard/Android/data/com.stripcheck.app/files
mkdir -p "$out"
adb root > /dev/null; adb wait-for-device
adb install -r "$(find apks -name 'app-debug.apk')" || exit 1
adb install -r "$(find apks -name 'app-debug-androidTest.apk')" || exit 1
adb shell settings put global animator_duration_scale "$slow"
adb shell settings put global transition_animation_scale "$slow"
adb shell settings put global window_animation_scale "$slow"
# The emulator's own apps sometimes stop answering while it starts. Their messages must not cover StripCheck.
adb shell settings put global hide_error_dialogs 1
# A quiet status bar.
adb shell settings put global sysui_demo_allowed 1
for extra in "enter" "clock -e hhmm 0930" "battery -e level 100 -e plugged false" "network -e wifi show -e level 4" ; do
    adb shell am broadcast -a com.android.systemui.demo -e command $extra > /dev/null
done
adb shell rm -f "$files/ready"
adb shell am instrument -w -r -e class "com.stripcheck.app.DemoVideo#$walk" -e slow "$slow" \
    com.stripcheck.app.test/com.stripcheck.app.TestRunner > "$out/result.txt" &
test=$!
until adb shell ls "$files/ready" 2>/dev/null | grep -q ready; do
    kill -0 $test 2>/dev/null || break
    sleep 0.2
done
# screenrecord stops after 180 s, so film in two halves.
adb shell "screenrecord --bit-rate 16000000 --time-limit 175 /sdcard/demo-1.mp4; screenrecord --bit-rate 16000000 --time-limit 175 /sdcard/demo-2.mp4" &
film=$!
wait $test
adb shell pkill -INT screenrecord; sleep 1; adb shell pkill -INT screenrecord
wait $film
adb pull /sdcard/demo-1.mp4 "$out"; adb pull /sdcard/demo-2.mp4 "$out"; adb pull "$files/marks.txt" "$out"
for picture in $(adb shell ls "$files" | tr -d '\r' | grep -E 'png|jpg'); do adb pull "$files/$picture" "$out"; done
adb logcat -d -s StripCheck AndroidRuntime TestRunner > "$out/logcat.txt"
cat "$out/result.txt"
grep -q '^OK (' "$out/result.txt"
