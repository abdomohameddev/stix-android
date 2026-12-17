#!/usr/bin/env bash
set -euxo pipefail

API=https://stix.codixa-labs.workers.dev

adb install -r apk/app-release.apk
adb shell am force-stop dev.codixa.stix || true
sleep 2

# record the cold launch, the auth entrance, guest entry and two tab switches
adb shell screenrecord --size 720x1560 --bit-rate 4000000 --time-limit 26 /sdcard/rec.mp4 &
REC=$!
sleep 2
adb shell am start -n dev.codixa.stix/.ui.LoginActivity
sleep 8
adb exec-out screencap -p > shot-login.png
adb shell input tap 540 1911
sleep 6
adb exec-out screencap -p > shot-home.png
adb shell input tap 724 2158
sleep 4
adb exec-out screencap -p > shot-explore.png
adb shell input tap 351 2158
sleep 4
adb exec-out screencap -p > shot-favorites.png
wait $REC || true
sleep 2
adb pull /sdcard/rec.mp4 rec.mp4 || true
ls -l rec.mp4 || true
