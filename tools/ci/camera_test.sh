#!/usr/bin/env bash
# Runs the one test that opens the camera, on the running emulator.
set -uo pipefail
# An emulator that has just started sometimes loses the connection in the middle of an install.
put() { for _ in 1 2 3; do adb install -r "$(find apks -name "$1")" && return; sleep 20; done; return 1; }
put app-debug.apk && put app-debug-androidTest.apk || exit 1
adb shell am instrument -w -r -e class com.stripcheck.app.PulseCameraTest com.stripcheck.app.test/com.stripcheck.app.TestRunner | tee camera.txt
adb logcat -d -s StripCheck System.out | tail -20
adb logcat -d -s CameraManager CameraService Camera3-Device | tail -20
# A test that was skipped for want of a camera has shown nothing.
grep -q '^OK (' camera.txt && ! grep -q 'INSTRUMENTATION_STATUS_CODE: -4' camera.txt
