#!/usr/bin/env bash
# CI-only Android 9 test. This runs on an emulator, not on a user's phone.
# Verify the package manager installs the next APK over the first one and
# preserves the same SharedPreferences file that stores weapons/progress.
set -euo pipefail
if [ "$#" -ne 3 ] || [[ ! "$3" =~ ^[1-9][0-9]*$ ]]; then
    echo "usage: $0 <first-apk> <newer-apk> <expected-new-version-code>" >&2
    exit 2
fi
EXPECTED_CODE="$3"
PKG=com.arena.duelist.debug
adb wait-for-device
SERIAL="$(adb get-serialno | tr -d '\r\n')"
if [[ "$SERIAL" != emulator-* ]]; then
    echo "refusing to modify a non-emulator device" >&2
    exit 1
fi
SDK="$(adb shell getprop ro.build.version.sdk | tr -d '\r\n')"
if [ "$SDK" != 28 ]; then
    echo "expected Android 9 / API 28 emulator, got API $SDK" >&2
    exit 1
fi
# Fresh emulator images are expected; do not touch any physical device.
adb uninstall "$PKG" >/dev/null 2>&1 || true
adb install "$1"
adb shell run-as "$PKG" mkdir -p shared_prefs
# Actual Profile keys: unlocked weapon, coins, character choices and pace.
printf '%s\n' '<?xml version="1.0" encoding="utf-8" standalone="yes" ?>' \
    '<map><boolean name="w49" value="true" /><int name="coins" value="4242" /><int name="character" value="3" /><int name="p2character" value="2" /><int name="match_pace" value="2" /></map>' \
    | adb shell "run-as $PKG sh -c 'cat > shared_prefs/duelist.xml'"
adb install -r "$2"
DUMP="$(adb shell dumpsys package "$PKG" | tr -d '\r')"
INSTALLED_CODE="$(printf '%s\n' "$DUMP" | sed -n 's/^[[:space:]]*versionCode=\([0-9]*\).*$/\1/p' | head -1)"
if [ "$INSTALLED_CODE" != "$EXPECTED_CODE" ]; then
    echo "expected installed versionCode $EXPECTED_CODE, got $INSTALLED_CODE" >&2
    exit 1
fi
PREFS="$(adb shell run-as "$PKG" cat shared_prefs/duelist.xml | tr -d '\r')"
if [[ "$PREFS" != *'name="w49" value="true"'* || "$PREFS" != *'name="coins" value="4242"'* \
        || "$PREFS" != *'name="character" value="3"'* || "$PREFS" != *'name="p2character" value="2"'* \
        || "$PREFS" != *'name="match_pace" value="2"'* ]]; then
    echo "profile preferences did not survive the APK update" >&2
    exit 1
fi
echo "PASS: Android 9 accepted the in-place update and kept weapon/coin/character/pace preferences"
