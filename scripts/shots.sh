#!/usr/bin/env bash
set -euxo pipefail

API=https://stix.codixa-labs.workers.dev

adb install -r apk/app-release.apk
adb shell am start -n dev.codixa.stix/.ui.MainActivity
sleep 25
adb exec-out screencap -p > shot-home.png

SLUG=$(curl -sS "$API/api/packs?limit=1" | python3 -c 'import sys,json;print(json.load(sys.stdin)["items"][0]["slug"])')
echo "slug: $SLUG"
if ! printf '%s' "$SLUG" | grep -qE '^[a-z0-9-]{1,64}$'; then
  echo "unexpected slug shape, not using it"
  SLUG=""
fi

adb root || true
adb wait-for-device
sleep 3

if [ -n "$SLUG" ]; then
  adb shell am start -n dev.codixa.stix/.ui.PackActivity --es pack_id "$SLUG" || true
  sleep 12
  adb shell dumpsys window 2>/dev/null | grep -E 'mCurrentFocus|mFocusedApp' || true
  adb exec-out screencap -p > shot-pack.png
  adb shell input keyevent 4
  sleep 5
fi

adb shell uiautomator dump /sdcard/ui.xml >/dev/null 2>&1 || true
adb shell cat /sdcard/ui.xml > ui.xml || true
COORDS=$(python3 - <<'PY'
import re
x = ''
try:
    x = open('ui.xml', encoding='utf-8', errors='ignore').read()
except Exception:
    pass
m = re.search(r'resource-id="[^"]*nav_about"[^>]*?bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"', x)
print("" if not m else f"{(int(m.group(1))+int(m.group(3)))//2} {(int(m.group(2))+int(m.group(4)))//2}")
PY
)
echo "about tap: $COORDS"
if [ -n "$COORDS" ]; then adb shell input tap $COORDS; fi
sleep 4
adb exec-out screencap -p > shot-about.png

# تحقق من التحديث, then capture what the check answered
adb shell input tap 541 722
sleep 6
adb exec-out screencap -p > shot-update.png
adb logcat -d -s STIX:I | tail -20 || true
