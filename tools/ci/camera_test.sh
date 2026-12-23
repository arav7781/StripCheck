#!/usr/bin/env bash
# Runs the one test that opens the camera, on the running emulator.
set -uo pipefail
adb install -r "$(find apks -name 'app-debug.apk')" && adb install -r "$(find apks -name 'app-debug-androidTest.apk')" || exit 1
adb shell am instrument -w -r -e class com.stripcheck.app.PulseCameraTest com.stripcheck.app.test/com.stripcheck.app.TestRunner | tee camera.txt
adb logcat -d -s StripCheck AndroidRuntime TestRunner System.out | tail -40
# A test that was skipped for want of a camera has shown nothing.
grep -q '^OK (' camera.txt && ! grep -q 'INSTRUMENTATION_STATUS_CODE: -4' camera.txt
