#!/usr/bin/env bash
set -euxo pipefail

API=https://stix.codixa-labs.workers.dev

adb install -r apk/app-release.apk
# keep the system's ANR/crash dialogs off the recording
adb shell settings put global hide_error_dialogs 1 || true
adb shell pm clear dev.codixa.stix || true
sleep 2

# cold launch -> auth entrance -> guest entry -> two tab switches, recorded
adb shell screenrecord --size 720x1560 --bit-rate 5000000 --time-limit 41 /sdcard/rec.mp4 &
REC=$!
sleep 2
adb shell am start -n dev.codixa.stix/.ui.LoginActivity
sleep 13
adb exec-out screencap -p > shot-login.png
# «تصفح بدون حساب»
adb shell input tap 540 1975
sleep 16
adb exec-out screencap -p > shot-home.png
# استكشف tab
adb shell input tap 756 2180
sleep 4
adb exec-out screencap -p > shot-explore.png
# المحفوظات tab
adb shell input tap 324 2180
sleep 4
adb exec-out screencap -p > shot-favorites.png
wait $REC || true
sleep 2
adb pull /sdcard/rec.mp4 rec.mp4 || true
ls -l rec.mp4 || true
