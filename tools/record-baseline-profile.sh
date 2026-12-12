#!/bin/zsh
# Records src/main/baseline-prof.txt: everything the launcher's motion needs, so that Android
# compiles it ahead of time instead of interpreting it during an animation.
#   ./gradlew :app:assembleRelease -PfullNames
#   tools/record-baseline-profile.sh emulator-5554        (an emulator with Google APIs, "adb root" works)
set -e
S=$1; P=com.tms.os.launcher; A=(adb -s $S)
cd "$(dirname "$0")/.."
$A install -r app/build.nosync/outputs/apk/release/app-release.apk
$A shell "cmd package compile --reset $P; am force-stop $P; cmd package set-home-activity $P/.MainActivity; input keyevent KEYCODE_HOME"; sleep 8
SIZE=($($A shell wm size | tail -1 | grep -oE '[0-9]+x[0-9]+' | tr x ' ')); W=$SIZE[1]; H=$SIZE[2]
x() { echo $((W * $1 / 100)); }; y() { echo $((H * $1 / 100)); }
home() { $A shell input keyevent KEYCODE_HOME; sleep 1; }
for round in 1 2 3; do
  home
  # pages, Today View, rubber band at both ends
  for i in 1 2 3 4; do $A shell input swipe $(x 85) $(y 52) $(x 25) $(y 52) 110; sleep 0.8; done
  # App Library: scroll, search, category
  $A shell input swipe $(x 50) $(y 70) $(x 50) $(y 35) 150; sleep 0.8; $A shell input swipe $(x 50) $(y 35) $(x 50) $(y 80) 200; sleep 0.8
  $A shell input tap $(x 50) $(y 8); sleep 1.2; $A shell input text a; sleep 0.8; $A shell input keyevent KEYCODE_BACK; sleep 0.8
  $A shell input tap $(x 40) $(y 91); sleep 1.2; $A shell input keyevent KEYCODE_BACK; sleep 0.9
  home; for i in 1 2; do $A shell input swipe $(x 20) $(y 52) $(x 80) $(y 52) 110; sleep 0.8; done
  $A shell input swipe $(x 50) $(y 70) $(x 50) $(y 40) 150; sleep 0.8
  home
  # Spotlight: pull, type, scroll, close by back, by tap and by pushing it up
  $A shell input swipe $(x 50) $(y 36) $(x 50) $(y 58) 250; sleep 1.2; $A shell input text set; sleep 1.5
  $A shell input swipe $(x 50) $(y 45) $(x 50) $(y 20) 150; sleep 0.8; home; sleep 0.5
  $A shell input swipe $(x 50) $(y 36) $(x 50) $(y 58) 250; sleep 1.2; $A shell input keyevent KEYCODE_BACK; sleep 0.8
  $A shell input swipe $(x 50) $(y 36) $(x 50) $(y 58) 250; sleep 1.2; $A shell input swipe $(x 50) $(y 45) $(x 50) $(y 15) 200; sleep 0.8
  # folder, icon menu, an app and back
  $A shell input tap $(x 38) $(y 29); sleep 1; $A shell input tap $(x 50) $(y 82); sleep 0.8
  $A shell input swipe $(x 38) $(y 57) $(x 38) $(y 57) 700; sleep 1; $A shell input tap $(x 50) $(y 86); sleep 0.8
  $A shell input tap $(x 38) $(y 48); sleep 2; home
done
$A root >/dev/null; sleep 2
$A shell "kill -s SIGUSR1 \$(pidof $P)"; sleep 4
$A shell "pm dump-profiles --dump-classes-and-methods $P" >/dev/null
$A shell "cat /data/misc/profman/$P-primary.prof.txt" | tr -d '\r' \
  | grep -E '^[HSP]*L(androidx/|com/tms/os/launcher/|kotlin/|kotlinx/|android/support/)' | sort -u > app/src/main/baseline-prof.txt
wc -l app/src/main/baseline-prof.txt; grep -c 'com/tms/os/launcher' app/src/main/baseline-prof.txt
