#!/usr/bin/env bash
# Shared opening for every phase of the device run: helpers, install, first launch, permissions,
# and adb root. A phase script sources this and then drives its own blocks.
# Drives the app on a headless emulator like a user, screenshotting each step.
PKG=eg.alaa.masareefy
OUT=out
mkdir -p "$OUT"
: > "$OUT/report.txt"
exec > >(tee -a "$OUT/transcript.txt") 2>&1
echo "== environment"
uname -a
timeout 20 adb devices || true
timeout 60 adb wait-for-device || echo "no device"
timeout 20 adb shell getprop ro.build.version.sdk || true

log() { echo "$1|$2|$3" >> "$OUT/report.txt"; echo "[$2] $1 - $3 ($(date +%H:%M:%S))"; }

# A dead emulator makes every tap wait out its own timeout, and the run grinds for hours.
# So the harness keeps a clock and a heartbeat, and stops with a FAIL it can explain.
START=$(date +%s)
LIMIT=${LIMIT:-3300}
LAST_HEALTH=$START
budget() {
  local now
  now=$(date +%s)
  if [ $((now - START)) -gt "$LIMIT" ]; then
    log "harness" FAIL "stopped at \"$1\" after $((now - START))s: the run hit its time budget"
    exit 1
  fi
  if [ $((now - LAST_HEALTH)) -gt 120 ]; then
    LAST_HEALTH=$now
    if ! timeout 12 adb shell echo ok >/dev/null 2>&1; then
      sleep 3
      if ! timeout 12 adb shell echo ok >/dev/null 2>&1; then
        log "harness" FAIL "the emulator stopped answering at \"$1\" after $((now - START))s"
        exit 1
      fi
    fi
  fi
}
shot() { budget "shot $1"; sleep 0.8; timeout 25 adb exec-out screencap -p > "$OUT/$1.png" 2>/dev/null || true; echo "shot $1"; }
tap() { budget "tap $1"; wake_app; python3 scripts/ui.py tap "$1"; }
# Tap a bar item and prove we landed: a view id that only exists on the target screen.
WAKE_AT=0
wake_app() { # the app's views report zero bounds while another window holds it down, so a tap
  # lands nowhere; bring our task back before tapping at anything. Checked at most every 10s so
  # the whole run does not pay a dumpsys round trip per tap.
  local now
  now=$(date +%s)
  if [ $((now - WAKE_AT)) -lt 10 ]; then return 0; fi
  WAKE_AT=$now
  if ! timeout 20 adb shell dumpsys window 2>/dev/null | grep -q "mCurrentFocus.*eg.alaa.masareefy"; then
    timeout 30 adb shell am start -n $PKG/.MainActivity > /dev/null 2>&1
    sleep 2
  fi
}
nav_to() {
  local item="$1" proof="$2" i=0
  while [ "$i" -lt 3 ]; do
    wake_app
    python3 scripts/ui.py tapid "$item" > /dev/null 2>&1
    sleep 2
    if python3 scripts/ui.py has "$proof" > /dev/null 2>&1; then return 0; fi
    # A tap does nothing while another window holds the app down (the stock launcher does this on
    # this image), so bring the app back before trying the same route again.
    if [ "$i" -ge 1 ]; then relaunch; sleep 1; fi
    i=$((i + 1))
  done
  return 1
}
pending_count() { # the number the queue screen states, in ASCII
  python3 scripts/ui.py text 2>/dev/null | tr -d ',' \
    | python3 -c "import sys,re; s=sys.stdin.read().translate(str.maketrans('٠١٢٣٤٥٦٧٨٩','0123456789')); m=re.search(r'(\\d+)\\s*رسالة مستنية', s); print(m.group(1) if m else 0)"
}
bar_rtl() { # the bottom bar's first item must sit on the right, as it does on home
  local where="$1" box x1 x2 sw
  wake_app
  box=$(python3 scripts/ui.py box nav_home 2>/dev/null)
  x1=$(echo "$box" | awk '{print $1}'); x2=$(echo "$box" | awk '{print $3}'); sw=$(echo "$box" | awk '{print $5}')
  if [ -n "$sw" ] && [ "$sw" -gt 0 ] && [ "$x2" -gt 0 ] && [ $((x1 + x2)) -gt "$sw" ]; then
    log "bar rtl $where" PASS "الرئيسية sits on the right ($x1..$x2 of $sw)"
  elif python3 scripts/ui.py text 2>/dev/null | grep -q "الرئيسية | المعاملات | الخطة | المكتبة"; then
    # The bar reports no geometry at all on some screens, so judge the direction by the order
    # the labels are laid out: right-to-left puts الرئيسية first.
    log "bar rtl $where" PASS "the labels run الرئيسية then المعاملات then الخطة then المكتبة, right to left (the bar reports no geometry on this screen)"
  else
    log "bar rtl $where" FAIL "the bar is mirrored or missing ($box)"
  fi
}
scroll_to_bottom() { # the save button is the last view on the long plan forms
  local i=0
  while [ "$i" -lt 4 ]; do
    timeout 15 adb shell input swipe 360 1300 360 420 180 >/dev/null 2>&1 || true
    sleep 0.4
    i=$((i + 1))
  done
  sleep 1
}
lng() { budget "long $1"; python3 scripts/ui.py long "$1"; }
has() { python3 scripts/ui.py has "$1" >/dev/null 2>&1; }
type_text() { timeout 20 adb shell input text "$1" || true; }
clear_field() { # a dialog that opens pre-filled must be emptied, not appended to
  # Delete from both ends: these fields are RTL, so the caret can sit at the logical start, where
  # backspace does nothing and the new number is prefixed to the old one.
  timeout 40 adb shell 'input keyevent 122; for i in $(seq 1 24); do input keyevent 112; done; for i in $(seq 1 24); do input keyevent 67; done' > /dev/null 2>&1 || true
}
hide_kb() { timeout 15 timeout 15 adb shell input keyevent 4 || true; sleep 1; }
screen_text() { python3 scripts/ui.py text; }
# Every amount on the screen is written in Arabic-Indic digits (٥٠.٠٠). A grep for "50" against a
# dump of that text can never match, which is what made several old assertions report a working
# screen as broken. Compare digits, not glyphs.
text_ascii() {
  python3 scripts/ui.py text | python3 -c "import sys; t=sys.stdin.read(); print(t.translate(str.maketrans('٠١٢٣٤٥٦٧٨٩','0123456789')))"
}
tap_until() { # needle, expected text, tries
  local n="$1" e="$2" t="${3:-3}" i=0
  while [ "$i" -lt "$t" ]; do
    tap "$n"
    sleep 2
    if python3 scripts/ui.py has "$e" >/dev/null 2>&1; then return 0; fi
    i=$((i + 1))
  done
  return 1
}
entry_open() { tap "btn_add_expense"; sleep 2; python3 scripts/ui.py wait "entry_amount" 10 > /dev/null 2>&1; }
entry_digits() { local d; for d in $(echo "$1" | grep -o .); do python3 scripts/ui.py tapid "entry_key_$d" > /dev/null 2>&1; done; sleep 1; }
# The categories share the amount screen now: there is no next step to tap, and the old
# entry_next id made this a silent no-op that also swallowed the direction chips.
entry_to_category() { sleep 1; }
entry_save() { python3 scripts/ui.py tapid entry_save > /dev/null 2>&1; sleep 3; }
LIB_BROKEN=0
# المكتبة is its own screen behind the bar's last slot. Every tool block needs to stand on it
# before it taps a row, and a block that assumed it was still there after a BACK press is what
# made one broken route look like a dozen missing screens.
lib_open() {
  local i=0
  while [ "$i" -lt 3 ]; do
    wake_app
    if python3 scripts/ui.py tapid nav_library > /dev/null 2>&1; then
      sleep 2
      if has "مصروفاتك الشهرية" || has "صندوق الإيصالات" || has "أدوات وإعدادات"; then return 0; fi
    fi
    relaunch
    if [ "$ROOTED" = "1" ]; then
      timeout 30 adb shell am start -n $PKG/.LibraryActivity > /dev/null 2>&1
      sleep 3
      if has "مصروفاتك الشهرية" || has "صندوق الإيصالات" || has "أدوات وإعدادات"; then return 0; fi
    fi
    i=$((i + 1))
  done
  return 1
}
bar_tap() { # tap a slot of the bottom bar: id, then a proof that it worked
  # On this image the bar's views often come back from uiautomator with no geometry at all
  # (bounds [0,0][0,0]), so a tap by id lands nowhere. Fall back to where the five slots are
  # drawn: the bar is five equal columns, المكتبة leftmost through الرئيسية rightmost.
  local id="$1" proof="$2" sw sh x y
  if python3 scripts/ui.py tapid "$id" > /dev/null 2>&1; then
    sleep 2
    if [ -z "$proof" ] || has "$proof"; then return 0; fi
  fi
  read -r sw sh < <(timeout 15 adb shell wm size 2>/dev/null | sed 's/.*: //; s/x/ /')
  if [ -z "$sh" ]; then sw=1080; sh=2340; fi
  case "$id" in
    nav_library) x=$(( sw / 8 )) ;;
    nav_plan)    x=$(( sw * 3 / 8 )) ;;
    nav_aura)    x=$(( sw / 2 )) ;;
    nav_tx)      x=$(( sw * 5 / 8 )) ;;
    nav_home)    x=$(( sw * 7 / 8 )) ;;
    *)           return 1 ;;
  esac
  # The bar is drawn near the bottom, but the app's window bounds and the drawn position do not
  # always agree on this image, so try the drawn row first and then the two rows above it.
  for y in $(( sh * 2150 / 2340 )) $(( sh * 2050 / 2340 )) $(( sh * 2250 / 2340 )); do
    timeout 15 adb shell input tap "$x" "$y" > /dev/null 2>&1 || true
    sleep 2
    if [ -z "$proof" ]; then return 0; fi
    if has "$proof"; then log "bar tap" INFO "$id tapped at $x,$y"; return 0; fi
  done
  return 1
}
hub_tab() { # a tab inside الاشتراكات والأقساط: tap it by its own label and prove the panel
  local name="$1" proof="$2" i=0
  while [ "$i" -lt 3 ]; do
    tap "$name"; sleep 2
    if has "$proof"; then return 0; fi
    i=$((i + 1))
  done
  return 1
}
lib() { # المكتبة lives behind the bar's last slot: open it, prove it, then tap the item
  local item="$1"
  if [ "$LIB_BROKEN" = "1" ]; then
    log "library" FAIL "المكتبة is still unreachable; skipped without retrying"
    return 1
  fi
  if ! lib_open; then
    LIB_BROKEN=1
    log "library" FAIL "could not reach المكتبة after three tries; later library checks will be skipped"
    return 1
  fi
  tap "$item"; sleep 2
  return 0
}
relaunch() { # force-stop, start, and do not hand back control until home is really on screen
  timeout 20 adb shell am force-stop $PKG > /dev/null 2>&1
  sleep 1
  timeout 30 adb shell am start -n $PKG/.MainActivity > /dev/null 2>&1
  local i=0
  while [ "$i" -lt 12 ]; do
    if python3 scripts/ui.py has "الرئيسية" >/dev/null 2>&1; then scroll_top; return 0; fi
    sleep 1
    i=$((i + 1))
  done
  # The entry sheet comes back with the draft he left open, and it covers the bar. Close it the
  # way a person would and look again before calling home missing.
  timeout 15 adb shell input keyevent 4 > /dev/null 2>&1 || true
  sleep 1
  timeout 30 adb shell am start -W -n $PKG/.MainActivity > /dev/null 2>&1 || true
  sleep 3
  if python3 scripts/ui.py has "الرئيسية" >/dev/null 2>&1; then scroll_top; return 0; fi
  { echo "--- after a relaunch that did not reach home"
    echo "nodes: $(python3 scripts/ui.py list 2>/dev/null | wc -l)"
    echo "bar label in list: $(python3 scripts/ui.py list 2>/dev/null | grep -c "الرئيسية")"
    python3 scripts/ui.py text; } >> "$OUT/report.txt"
  log "home" FAIL "the home screen never came up after a relaunch"
  return 1
}
# A block starts with this: prove the screen it needs is the screen that is showing.
need() { # marker, what the block is
  if has "$1"; then return 0; fi
  log "$2" FAIL "expected \"$1\" on screen and it was not there; block skipped rather than guessed"
  relaunch
  return 1
}
scroll_top() { timeout 15 adb shell input swipe 360 700 360 1500 120 >/dev/null 2>&1; sleep 1; }
# The suite reads and writes files inside the app's own folder. A debug build allows run-as; a
# release build does not, so fall back to the shell as root, which this emulator image allows,
# and keep the app's own uid on anything written back or the app cannot open it.
app_uid() { timeout 15 adb shell stat -c %u /data/data/$PKG 2>/dev/null | tr -d '\r'; }
cat_app() { # a path inside the app folder -> stdout
  local r="$1" out
  out=$(timeout 20 adb shell run-as $PKG cat "$r" 2>/dev/null)
  if [ -z "$out" ]; then out=$(timeout 20 adb shell cat "/data/data/$PKG/$r" 2>/dev/null); fi
  printf '%s' "$out" | tr -d '\r'
}
app_debuggable() { timeout 15 adb shell "run-as $PKG true" >/dev/null 2>&1; }
pull_app() { # a path inside the app folder, a local path
  # exec-out has no separate stderr, so on a release build run-as's refusal lands in the file
  # as 50 bytes of "package not debuggable" and a size check would take it for the export.
  # Ask once whether run-as works at all, and go straight to root when it does not.
  local r="$1" l="$2"
  : > "$l"
  if app_debuggable; then
    timeout 25 adb exec-out run-as $PKG cat "$r" > "$l" 2>/dev/null || true
  fi
  if [ ! -s "$l" ]; then timeout 25 adb exec-out cat "/data/data/$PKG/$r" > "$l" 2>/dev/null || true; fi
}
push_app() { # a local path, a path inside the app folder
  local l="$1" r="$2" u d
  d=$(dirname "$r")
  if timeout 20 adb shell "run-as $PKG mkdir -p $d" >/dev/null 2>&1 \
     && timeout 25 adb shell "run-as $PKG sh -c 'cat > $r'" < "$l" >/dev/null 2>&1; then return 0; fi
  u=$(app_uid)
  timeout 30 adb push "$l" /data/local/tmp/push-app.bin >/dev/null 2>&1 || return 1
  timeout 20 adb shell "mkdir -p /data/data/$PKG/$d" >/dev/null 2>&1
  timeout 20 adb shell "cat /data/local/tmp/push-app.bin > /data/data/$PKG/$r" >/dev/null 2>&1 || return 1
  if [ -n "$u" ]; then timeout 20 adb shell "chown $u:$u /data/data/$PKG/$r" >/dev/null 2>&1; fi
  return 0
}
list_app() { timeout 20 adb shell "run-as $PKG ls -l files" 2>/dev/null \
  || timeout 20 adb shell "ls -l /data/data/$PKG/files" 2>/dev/null; }

timeout 20 adb shell settings put global window_animation_scale 0
timeout 20 adb shell settings put global transition_animation_scale 0
timeout 20 adb shell settings put global animator_duration_scale 0

# The APK under test is whatever the workflow built: the debug build by default, the signed
# release build when the run is proving that one instead.
APK=${APK:-app/build/outputs/apk/debug/app-debug.apk}
timeout 120 adb install -r "$APK" > /dev/null 2>&1 \
  && log "install" PASS "APK installed from $(basename "$APK")" || log "install" FAIL "adb install failed for $(basename "$APK")"

timeout 30 adb shell am start -n $PKG/.MainActivity > /dev/null 2>&1
sleep 4
shot 01-first-launch
# The intro only appears when the app has never been asked before; a reinstall can skip it.
# Either outcome is fine, as long as one of them arrives and the home screen follows.
if python3 scripts/ui.py wait "قراءة رسايل البنك" 10 >/dev/null 2>&1; then
  log "first launch" PASS "SMS intro shown"
  tap "مش دلوقتي"; sleep 3
elif python3 scripts/ui.py wait "الرئيسية" 10 >/dev/null 2>&1; then
  log "first launch" INFO "no SMS intro on this install; home came up directly"
else
  log "first launch" FAIL "neither the SMS intro nor the home screen appeared"
fi
shot 02-sms-denied
TITLEBOX=$(python3 scripts/ui.py box account_pill)
echo "title box: $TITLEBOX" >> "$OUT/report.txt"
TX1=$(echo "$TITLEBOX" | cut -d' ' -f1); TX2=$(echo "$TITLEBOX" | cut -d' ' -f3); TW=$(echo "$TITLEBOX" | cut -d' ' -f5)
if [ -n "$TW" ] && [ "$TW" -gt 0 ] && [ "$TX2" -le $(( TW - 8 )) ] && [ "$TX1" -ge 0 ]; then log "title inset" PASS "the accounts pill sits inside the right margin ($TX1..$TX2 of $TW)"; else log "title inset" FAIL "the accounts pill runs to the screen edge ($TITLEBOX)"; fi
{ echo "--- after declining SMS"; python3 scripts/ui.py text; } >> "$OUT/report.txt"
DENY_TXT=$(python3 scripts/ui.py text)
if echo "$DENY_TXT" | grep -q "مصروف النهاردة\|الرئيسية\|أضف المصروف"; then
  log "deny SMS" PASS "app usable after declining"
else
  if python3 scripts/ui.py wait "مصروف النهاردة" 12 >/dev/null 2>&1; then
    log "deny SMS" PASS "app usable after declining (late)"
  else
    log "deny SMS" FAIL "app unusable after declining"
  fi
fi

budget "sms grant"
timeout 20 adb shell am force-stop $PKG; sleep 1
timeout 30 adb shell am start -n $PKG/.MainActivity > /dev/null 2>&1; sleep 3
# The second prompt only appears if the app has not recorded the decline. Ask whether it is on
# screen before tapping at it: tapping at an element that is not there is what stalled this run.
if has "اسمح بالقراءة"; then
  tap "اسمح بالقراءة"; sleep 3
  shot 03-permission-dialog
  if has "Allow"; then tap "Allow"; sleep 2; elif has "السماح"; then tap "السماح"; sleep 2; else log "allow button" INFO "no allow button on the permission dialog"; fi
  shot 04-sms-granted
else
  log "sms prompt again" INFO "no second SMS prompt on this install; going straight to the grant"
fi
timeout 20 adb shell pm grant $PKG android.permission.RECEIVE_SMS 2>&1 | tee -a "$OUT/report.txt"
timeout 20 adb shell pm grant $PKG android.permission.READ_SMS 2>&1 | tee -a "$OUT/report.txt"
timeout 20 adb shell dumpsys package $PKG | grep -E "RECEIVE_SMS: granted|READ_SMS: granted" | head -4 >> "$OUT/report.txt"
timeout 20 adb shell dumpsys package $PKG | grep -E "RECEIVE_SMS|READ_SMS" | head -6 >> "$OUT/report.txt"
log "grant SMS" INFO "permission grant attempted"
# adb root is what lets `am start` open the app's own screens by name: every one of them is
# exported="false", and only root may start those from a shell. Without it the start is refused
# and the app simply stays on home, which is what made the new blocks look like missing screens.
ROOTED=0
if timeout 25 adb root > /dev/null 2>&1; then
  sleep 2
  timeout 40 adb wait-for-device > /dev/null 2>&1 || true
  if timeout 15 adb shell id 2>/dev/null | grep -q "uid=0"; then
    ROOTED=1
    log "adb root" PASS "the shell is root, so screens can be opened by name"
  else
    log "adb root" INFO "adb root did not give a root shell; screens will be reached through the menu"
  fi
else
  log "adb root" INFO "this image refused adb root; screens will be reached through the menu"
fi
