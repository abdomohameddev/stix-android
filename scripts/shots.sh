#!/usr/bin/env bash
set -euxo pipefail

API=https://stix.codixa-labs.workers.dev

adb install -r apk/app-release.apk
adb shell am start -n dev.codixa.stix/.ui.LoginActivity
sleep 8
adb exec-out screencap -p > shot-login.png

# «تصفح بدون حساب»
adb shell input tap 540 2015
sleep 22
adb exec-out screencap -p > shot-home.png

# استكشف tab
adb shell input tap 756 2180
sleep 8
adb exec-out screencap -p > shot-explore.png

# بحث tab + a real query (creator username is latin, so adb can type it)
adb shell input tap 540 2180
sleep 3
adb shell input tap 540 200
sleep 2
# the field is RTL, so adb insertion reverses latin: type the reverse to land on "stix"
adb shell input text "xits"
sleep 5
adb exec-out screencap -p > shot-search.png
# hide the keyboard so the nav bar is reachable for the next taps
adb shell input keyevent 4
sleep 2

# حسابي tab
adb shell input tap 108 2180
sleep 6
adb exec-out screencap -p > shot-account.png

# home, long-press the first card to save it, then المحفوظات
adb shell input tap 972 2180
sleep 4
adb shell input swipe 816 1832 816 1832 1300
sleep 3
adb shell input tap 324 2180
sleep 5
adb exec-out screencap -p > shot-favorites.png

SLUG=$(curl -sS "$API/api/packs?limit=1" | python3 -c 'import sys,json;print(json.load(sys.stdin)["items"][0]["slug"])')
if ! printf '%s' "$SLUG" | grep -qE '^[a-z0-9-]{1,64}$'; then SLUG=""; fi
adb root || true
adb wait-for-device
sleep 3
if [ -n "$SLUG" ]; then
  adb shell am start -n dev.codixa.stix/.ui.PackActivity --es pack_id "$SLUG" || true
  sleep 12
  adb exec-out screencap -p > shot-pack.png
fi
