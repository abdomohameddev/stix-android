#!/usr/bin/env bash
set -euxo pipefail

adb install -r apk/app-release.apk
adb shell am start -n dev.codixa.stix/.ui.MainActivity
sleep 20
adb exec-out screencap -p > shot-home.png

# open the first pack from the trending row (right-most card, RTL)
adb shell input tap 816 1832
sleep 10
adb exec-out screencap -p > shot-pack.png

adb shell input keyevent 4
sleep 4
# التطبيق tab, bottom-left
adb shell input tap 237 2084
sleep 4
adb exec-out screencap -p > shot-about.png
