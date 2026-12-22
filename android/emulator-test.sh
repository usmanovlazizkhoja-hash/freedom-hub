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
"$SDK/emulator/emulator" -avd hub -no-window -no-audio -no-boot-anim -no-snapshot -gpu swiftshader_indirect -memory 4096 -cores 4 > emulator.log 2>&1 &
trap '$ADB emu kill || true; sleep 5' EXIT
timeout 300 $ADB wait-for-device shell 'while [ "$(getprop sys.boot_completed)" != 1 ]; do sleep 1; done' \
  || { echo "the emulator did not start"; tail -40 emulator.log; exit 1; }
$ADB shell settings put global window_animation_scale 0
$ADB shell settings put global transition_animation_scale 0
$ADB shell settings put global animator_duration_scale 0
$ADB shell input keyevent 82
$ADB shell dumpsys webviewupdate | grep -i "current webview" || true
$ADB logcat -c
RESULT=0
if [ "$2" = full ]; then
  $ADB install -r app/build/outputs/apk/debug/app-debug.apk
  $ADB install -r app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk
  $ADB shell am instrument -w -r -e hubKey "$KEY" $APP.test/androidx.test.runner.AndroidJUnitRunner | tee tests.log \
    | grep -vE "^INSTRUMENTATION_STATUS: (id|numtests|current|class)=|^$" | head -400 || true
  grep -q "^OK (" tests.log || RESULT=1
  $ADB pull /sdcard/Pictures/hub/. shots/ || true
  echo "== notes"; $ADB logcat -d -s System.out:I | grep HUB || true
  $ADB logcat -d | grep -E "AndroidRuntime|FATAL" | head -40 || true
  $ADB uninstall $APP
fi
# The small signed build that people get must start as well.
$ADB install -r app/build/outputs/apk/release/app-release.apk
$ADB shell am start -W -n $APP/freedomhub.MainActivity
sleep 12
$ADB exec-out screencap -p > "shots/release-$2.png"
$ADB shell pidof $APP || { $ADB logcat -d | grep -A30 FATAL | head -60; RESULT=1; }
exit $RESULT
