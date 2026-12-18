#!/usr/bin/env bash
# Five photographs for three open questions: the bar before and after, the today card with the
# safe line off and on, and the queue as it is against the same queue grouped by merchant.
# Synthetic data only: the demo seed and CI-authored messages.
set -u
PKG=eg.alaa.masareefy
OUT=${OUT:-out}
mkdir -p "$OUT"

install_apk() {
  adb uninstall "$PKG" > /dev/null 2>&1 || true
  adb install -r "$1" > /dev/null 2>&1 || { echo "install failed: $1"; exit 1; }
}

start_home() { # extra args
  adb shell am force-stop "$PKG" > /dev/null 2>&1 || true
  adb shell am start -n "$PKG/.MainActivity" "$@" > /dev/null 2>&1 || true
  sleep 7
  # The first launch asks about reading bank messages. Decline it by the button, then by a back
  # press, so the card is not sitting over the screen in every photograph.
  for label in "مش دلوقتي" "Not now"; do
    if python3 scripts/ui.py tap "$label" > /dev/null 2>&1; then sleep 2; break; fi
  done
  # No back press here: it closed the app and every later photograph was of the launcher.
  if ! adb shell dumpsys window 2>/dev/null | grep -q "mCurrentFocus.*$PKG"; then
    adb shell am start -n "$PKG/.MainActivity" > /dev/null 2>&1 || true
    sleep 5
  fi
}

shot() {
  adb exec-out screencap -p > "$OUT/$1" 2>/dev/null
  echo "shot $1 bytes=$(wc -c < "$OUT/$1")"
}

echo "== 1 before: the five-slot bar"
install_apk /tmp/old.apk
start_home --ez seed_demo true
shot 1-before-bar.png

echo "== 2 after: the four-slot bar"
install_apk /tmp/new.apk
start_home --ez seed_demo true
shot 2-after-bar.png

echo "== 3 the today card with the safe line on"
install_apk /tmp/safe.apk
start_home --ez seed_demo true
shot 3-safe-line-on.png

echo "== 4 before: the queue as it is"
install_apk /tmp/new.apk
adb shell pm grant "$PKG" android.permission.RECEIVE_SMS > /dev/null 2>&1 || true
adb shell pm grant "$PKG" android.permission.READ_SMS > /dev/null 2>&1 || true
adb shell pm grant "$PKG" android.permission.RECEIVE_SMS > /dev/null 2>&1 || true
start_home --ez seed_demo true
i=0
for merchant in "NILE MART" "CARREFOUR" "UBER" "TALABAT" "SHELL" "AMAZON EG"; do
  for n in 11 23 37 41 53 67 79 83 97 101 113; do
    i=$((i + 1))
    adb emu sms send CIB "Purchase of EGP $n.$((i % 10))0 at $merchant card 3390 on 15-10-2026" > /dev/null 2>&1 || true
    sleep 0.4
  done
done
echo "messages sent: $i"
adb shell am force-stop "$PKG" > /dev/null 2>&1 || true
sleep 2
adb shell am start -n "$PKG/.MainActivity" > /dev/null 2>&1 || true
sleep 8
# The queue opens from its row on home; starting the activity directly does not take.
python3 scripts/ui.py tap "عندك حاجات محتاجة تأكيد" > /dev/null 2>&1 || true
sleep 6
shot 4-before-queue.png

echo "== 5 after: the same queue grouped by merchant"
# Installed over the same data: the messages must still be there to be grouped.
adb install -r /tmp/grouped.apk > /dev/null 2>&1 || { echo "install failed: grouped"; exit 1; }
adb shell am force-stop "$PKG" > /dev/null 2>&1 || true
sleep 2
adb shell am start -n "$PKG/.MainActivity" > /dev/null 2>&1 || true
sleep 8
python3 scripts/ui.py tap "عندك حاجات محتاجة تأكيد" > /dev/null 2>&1 || true
sleep 6
shot 5-after-queue-grouped.png
adb logcat -d -s AndroidRuntime 2>/dev/null | tail -20 > out/crash-grouped.txt || true

echo "== done"
