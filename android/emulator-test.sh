#!/bin/bash
# Usage: emulator-test.sh system-image full|look
# "full" runs all tests, then opens the release build. "look" only opens the release build and takes a picture.
set -eo pipefail
cd "$(dirname "$0")"
SDK=$ANDROID_HOME ADB=$ANDROID_HOME/platform-tools/adb APP=io.github.usmanovlazizkhoja_hash.freedomhub
export ANDROID_AVD_HOME=$HOME/.android/avd # otherwise the two tools below may look in different places
mkdir -p shots "$ANDROID_AVD_HOME"
echo no | "$SDK/cmdline-tools/latest/bin/avdmanager" create avd -f -n "hub" -k "$1" -d pixel_6 > /dev/null
echo "disk.dataPartition.size=4G" >> "$ANDROID_AVD_HOME/hub.avd/config.ini"
pkill -f KotlinCompileDaemon || true # the build is over, the phone needs its memory
free -m | sed -n 2p
"$SDK/emulator/emulator" -avd hub -no-window -no-audio -no-boot-anim -no-snapshot -gpu swangle -memory 6144 -cores 2 > emulator.log 2>&1 &
EMULATOR=$!
# Every command has a time limit: a phone that hangs must not hold the whole check.
adb() { timeout "${LIMIT:-60}" "$ADB" "$@"; }
trap 'adb emu kill || true; sleep 5; kill -9 $EMULATOR 2> /dev/null || true' EXIT
LIMIT=400 adb wait-for-device shell 'while [ "$(getprop sys.boot_completed)" != 1 ]; do sleep 1; done' \
  || { echo "the emulator did not start"; tail -40 emulator.log; exit 1; }
adb shell settings put global window_animation_scale 0
adb shell settings put global transition_animation_scale 0
adb shell settings put global animator_duration_scale 0
adb shell settings put secure immersive_mode_confirmations confirmed
adb shell input keyevent 82
adb shell dumpsys webviewupdate | grep -i "current webview" || true
sleep 30 # the phone finishes its first start
RESULT=0
# The small signed build that people get must start.
LIMIT=180 adb install -r app/build/outputs/apk/release/app-release.apk
adb shell am start -W -n $APP/freedomhub.MainActivity
sleep 20
adb exec-out screencap -p > "shots/release-$2.png"
adb shell pidof $APP || { adb logcat -d | grep -A30 FATAL | head -60; RESULT=1; }
if [ "$2" = full ]; then
  adb uninstall $APP
  LIMIT=180 adb install -r app/build/outputs/apk/debug/app-debug.apk
  LIMIT=180 adb install -r app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk
  # The phone may crash, so the pictures are taken from it all the time.
  (while sleep 15; do adb pull /sdcard/Pictures/hub/. shots/ > /dev/null 2>&1 || true; done) &
  PULL=$!
  # ONLY names the tests to run, for example "TrafficTest#downloadsFinishCancelAndFail ScreensTest".
  for TESTS in ${ONLY:-TrafficTest ScreensTest}; do
    adb logcat -c || true
    LIMIT=${TESTS_LIMIT:-700} adb shell am instrument -w -r -e survey "${SURVEY:-no}" -e hubKey "$KEY" -e class freedomhub.$TESTS \
      $APP.test/androidx.test.runner.AndroidJUnitRunner > tests.log || echo "$TESTS: stopped by the time limit"
    grep -vE "^INSTRUMENTATION_STATUS: (id|numtests|current|class|stream)=|^$" tests.log | head -300 || true
    grep -q "^OK (" tests.log || RESULT=1
    adb logcat -d -s System.out:I | grep HUB || true
    adb logcat -d | grep -E "AndroidRuntime|FATAL|ANR in|lowmemorykiller" | head -40 || true
    adb shell am force-stop $APP || true
  done
  kill $PULL || true
  adb pull /sdcard/Pictures/hub/. shots/ || true
  free -m | sed -n 2p; tail -5 emulator.log
fi
exit $RESULT
