#!/usr/bin/env bash
# CI-only smoke test on the Android 9 emulator after the upgrade check.
# This uses ADB inside CI; players do not need ADB, root, or a desktop.
set -euo pipefail
PKG=com.arena.duelist.debug
SERIAL="$(adb get-serialno | tr -d '\r\n')"
SDK="$(adb shell getprop ro.build.version.sdk | tr -d '\r\n')"
if [[ "$SERIAL" != emulator-* || "$SDK" != 28 ]]; then
    echo "refusing to run UI test outside an Android 9 emulator" >&2; exit 1
fi
SIZE="$(adb shell wm size | tr -d '\r' | sed -n 's/.*size: \([0-9][0-9]*x[0-9][0-9]*\).*/\1/p' | tail -1)"
if [[ "$SIZE" != *x* ]]; then echo "could not read display size" >&2; exit 1; fi
WIDTH="${SIZE%x*}"; HEIGHT="${SIZE#*x}"
if ((WIDTH<HEIGHT)); then TMP="$WIDTH"; WIDTH="$HEIGHT"; HEIGHT="$TMP"; fi
# Game's canvas has 540 virtual height units. Convert the center of each
# dynamically placed button back to pixels, accounting for a compact layout.
read -r CHAR_X CHAR_Y FIRST_X FIRST_Y PLAYER_Y SETTINGS_X HELP_X <<< "$(awk -v w="$WIDTH" -v h="$HEIGHT" 'BEGIN {
    s=h/540; vw=w/s; wide=(vw>=820); compact=(vw<880);
    charX=wide?156:134; charY=wide?497:487;
    settingsX=wide?51:41; helpX=wide?261:227;
    avail=vw-44-(compact?148:260)-18; if(avail<260) avail=260;
    firstX=44+(avail-18)/8; firstY=142+(compact?16:19);
    playerY=wide?183:138;
    printf "%d %d %d %d %d %d %d",charX*s,charY*s,firstX*s,firstY*s,playerY*s,settingsX*s,helpX*s;
}')"
CENTER=$((WIDTH/2))
SPEED_Y=$((HEIGHT*495/540))
FIGHT_Y=$((HEIGHT*439/540))
PAUSE_SPEED_Y=$((HEIGHT*224/540))
RULE_X=$((HEIGHT*80/540))
GRAVITY_Y=$((HEIGHT*125/540))
PAUSE_X=$((WIDTH-HEIGHT*40/540))
PAUSE_Y=$((HEIGHT*108/540))

tap() { adb shell input tap "$1" "$2"; sleep 1; }
expect_pref() {
    local key="$1" value="$2" prefs=""
    for _ in 1 2 3 4 5; do
        prefs="$(adb shell run-as "$PKG" cat shared_prefs/duelist.xml | tr -d '\r')"
        if [[ "$prefs" == *"name=\"$key\" value=\"$value\""* ]]; then return 0; fi
        sleep 1
    done
    echo "expected preference $key=$value after UI interaction" >&2
    echo "$prefs" >&2
    exit 1
}
# The preceding upgrade check seeded P1=NINJA (3), pace=SLOWER (2).
adb shell am start -W -n "$PKG/com.arena.duelist.MainActivity" >/dev/null
sleep 4
tap "$HELP_X" "$CHAR_Y"                 # HOW TO PLAY
adb shell input keyevent KEYCODE_BACK
sleep 1
tap "$SETTINGS_X" "$CHAR_Y"             # labelled SETTINGS gear
tap "$RULE_X" "$GRAVITY_Y"              # Gravity: ON -> OFF
expect_pref gravity false
tap "$RULE_X" "$GRAVITY_Y"              # restore the original rule
expect_pref gravity true
adb shell input keyevent KEYCODE_BACK
sleep 1
tap "$CHAR_X" "$CHAR_Y"                 # clearly labelled CHARACTERS
tap "$FIRST_X" "$FIRST_Y"               # CLASSIC
expect_pref character 0
adb shell input keyevent KEYCODE_BACK
sleep 1
tap "$CENTER" "$PLAYER_Y"               # 1 PLAYER
tap "$CENTER" "$SPEED_Y"                # SLOWER -> NORMAL
expect_pref match_pace 0
tap "$CENTER" "$FIGHT_Y"                # start match
tap "$PAUSE_X" "$PAUSE_Y"               # in-match pause icon
tap "$CENTER" "$PAUSE_SPEED_Y"          # NORMAL -> SLOW
expect_pref match_pace 1
adb shell am force-stop "$PKG"
echo "PASS: Android 9 touchscreen opened help/settings, toggled Gravity, changed character and pace, and used the HUD pause icon"
