#!/usr/bin/env bash
# Drives the debug APK on a running emulator and saves README screenshots.
# `input tap` cannot hold several fingers, so multi-finger shots use the debug-only
# DemoHook extras (see app/src/debug/.../DemoHook.kt).
# Usage: bash scripts/take-screenshots.sh [output-dir]
set -euo pipefail

PKG=com.hbajee.chooser
APK=app/build/outputs/apk/debug/app-debug.apk
OUT=${1:-screenshots}
mkdir -p "$OUT"

adb wait-for-device
adb install -r "$APK"

adb shell settings put global window_animation_scale 0
adb shell settings put global transition_animation_scale 0
adb shell settings put global animator_duration_scale 1

# Clean status bar.
adb shell settings put global sysui_demo_allowed 1
demo() { adb shell am broadcast -a com.android.systemui.demo -e command "$@" | grep -v "^Broadcasting" || true; }
clean_status_bar() {
  demo enter
  demo clock -e hhmm 0930
  demo battery -e level 100 -e plugged false
  demo network -e wifi show -e level 4 -e mobile show -e datatype none -e level 4
  demo notifications -e visible false
}

# SystemUI may still be starting right after boot; give it time.
sleep 10
clean_status_bar

# Taps "Wait" on a system "isn't responding" dialog if one is showing.
dismiss_anr() {
  adb shell uiautomator dump /sdcard/ui.xml >/dev/null 2>&1 || return 0
  adb shell cat /sdcard/ui.xml > /tmp/anr.xml 2>/dev/null || return 0
  grep -q "responding" /tmp/anr.xml || return 0
  local node; node=$(grep -o '<node [^>]*text="Wait"[^>]*>' /tmp/anr.xml | head -1 || true)
  [ -z "$node" ] && return 0
  read -r x1 y1 x2 y2 < <(echo "$node" | sed -E 's/.*bounds="\[([0-9]+),([0-9]+)\]\[([0-9]+),([0-9]+)\]".*/\1 \2 \3 \4/')
  echo "dismissing ANR dialog"
  adb shell input tap $(( (x1 + x2) / 2 )) $(( (y1 + y2) / 2 ))
  sleep 1
}

# Re-apply demo mode before every shot: SystemUI sometimes drops it.
shot() { sleep "${2:-1}"; dismiss_anr; clean_status_bar; sleep 0.3; adb exec-out screencap -p > "$OUT/$1.png"; echo "saved $1"; }

# Prints "x y" for the centre of the view with the given resource id, content-desc or text.
find_view() {
  local node="" try
  for try in 1 2 3 4 5 6; do
    adb shell uiautomator dump /sdcard/ui.xml >/dev/null 2>&1 || true
    adb shell cat /sdcard/ui.xml > /tmp/ui.xml 2>/dev/null || true
    node=$(grep -o "<node [^>]*resource-id=\"$PKG:id/$1\"[^>]*>" /tmp/ui.xml | head -1 || true)
    if [ -z "$node" ] && [ -n "${2:-}" ]; then
      node=$(grep -o "<node [^>]*\(content-desc\|text\)=\"$2\"[^>]*>" /tmp/ui.xml | head -1 || true)
    fi
    [ -n "$node" ] && break
    echo "view $1 not found (try $try), waiting" >&2
    grep -o 'text="Wait"' /tmp/ui.xml >/dev/null && adb shell input keyevent KEYCODE_ENTER || true
    sleep 3
  done
  if [ -z "$node" ]; then echo "view $1 not found" >&2; return 1; fi
  read -r x1 y1 x2 y2 < <(echo "$node" | sed -E 's/.*bounds="\[([0-9]+),([0-9]+)\]\[([0-9]+),([0-9]+)\]".*/\1 \2 \3 \4/')
  echo "$(( (x1 + x2) / 2 )) $(( (y1 + y2) / 2 ))"
}

tap() { local xy; xy=$(find_view "$@"); adb shell input tap $xy; }

launch() {
  adb shell am force-stop "$PKG"
  adb shell am start -W -n "$PKG/.MainActivity" >/dev/null
}

# launch_demo <mode> <teams> <fingers> [freeze-ms]
launch_demo() {
  local extra=""
  [ -n "${4:-}" ] && extra="--el demo_freeze $4"
  adb shell am force-stop "$PKG"
  adb shell "am start -W -n $PKG/.MainActivity --es demo_mode $1 --ei demo_teams $2 --es demo_fingers '$3' $extra" >/dev/null
}

FOUR='0.28,0.30;0.72,0.26;0.30,0.68;0.70,0.62'
FIVE='0.25,0.34;0.70,0.28;0.50,0.55;0.27,0.76;0.74,0.72'
SIX='0.22,0.30;0.55,0.24;0.80,0.40;0.24,0.62;0.55,0.70;0.80,0.80'
EIGHT='0.20,0.26;0.50,0.22;0.80,0.30;0.30,0.50;0.70,0.52;0.18,0.78;0.50,0.80;0.82,0.76'

adb shell pm clear "$PKG" >/dev/null

# ---- English ----
adb shell cmd locale set-app-locales "$PKG" --locales en
launch
for i in 1 2 3; do sleep 5; dismiss_anr; done
shot 01_home_en 2

launch_demo single 2 "$FOUR" 350
shot 02_fingers_en 3

launch_demo single 2 "$FIVE" 1900
shot 03_countdown_en 3

launch_demo single 2 "$FIVE"
shot 04_winner_en 6

launch_demo teams 2 "$SIX"
shot 05_teams2_en 6

launch_demo teams 3 "$EIGHT"
shot 06_teams3_en 6

# Language menu.
launch
sleep 3
tap overflow "More options"
sleep 2
tap none "Language"
shot 07_language_en 3
adb shell input keyevent KEYCODE_BACK

# ---- Bengali ----
adb shell cmd locale set-app-locales "$PKG" --locales bn
launch_demo single 2 "$FOUR" 1300
shot 08_countdown_bn 3

launch_demo single 2 "$FOUR"
shot 09_winner_bn 6

demo exit
ls -l "$OUT"
