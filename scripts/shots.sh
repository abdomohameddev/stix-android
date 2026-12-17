#!/usr/bin/env bash
set -euxo pipefail

adb install -r apk/app-release.apk
adb shell am start -n dev.codixa.stix/.ui.MainActivity
sleep 18
adb exec-out screencap -p > shot-home.png

adb shell uiautomator dump /sdcard/ui.xml >/dev/null 2>&1 || true
adb shell cat /sdcard/ui.xml > ui.xml || true
COORDS=$(python3 - <<'PY'
import re
try:
    x = open('ui.xml', encoding='utf-8', errors='ignore').read()
except Exception:
    x = ''
m = re.search(r'resource-id="[^"]*pack_name"[^>]*?bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"', x)
if m:
    x1, y1, x2, y2 = map(int, m.groups())
    print((x1 + x2) // 2, (y1 + y2) // 2 + 60)
else:
    print(540, 1500)
PY
)
echo "tap $COORDS"
adb shell input tap $COORDS
sleep 10
adb exec-out screencap -p > shot-pack.png

adb shell input keyevent 4
sleep 3
adb shell input tap 170 2200
sleep 4
adb exec-out screencap -p > shot-about.png
adb exec-out screencap -p > shot-about2.png
