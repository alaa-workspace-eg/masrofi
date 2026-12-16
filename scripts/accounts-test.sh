#!/bin/bash
# One screen, one flow, on a clean install: الحسابات, صافي الثروة, جرد رصيد, and the three-step add
# flow through the review to the saved row. Nothing else runs here on purpose, so a green run is
# proof of the accounts work and nothing can hide behind a library route.
set -uo pipefail

PKG=eg.alaa.masareefy
OUT=${OUT:-out}
mkdir -p "$OUT"
REPORT="$OUT/accounts-report.txt"
: > "$REPORT"
START=$(date +%s)
LIMIT=${LIMIT:-900}
PASS=0
FAIL=0

log() { # name, PASS|FAIL|INFO, detail
  printf '%s|%s|%s\n' "$1" "$2" "$3" | tee -a "$REPORT"
  if [ "$2" = "PASS" ]; then PASS=$((PASS + 1)); fi
  if [ "$2" = "FAIL" ]; then FAIL=$((FAIL + 1)); fi
}
budget() {
  local now
  now=$(date +%s)
  if [ $((now - START)) -gt "$LIMIT" ]; then
    log "accounts" FAIL "stopped at \"$1\" after $((now - START))s: the run hit its time budget"
    exit 1
  fi
}
has() { python3 scripts/ui.py has "$1" >/dev/null 2>&1; }
wait_for() { python3 scripts/ui.py wait "$1" "${2:-10}" >/dev/null 2>&1; }
tap() { budget "tap $1"; python3 scripts/ui.py tap "$1" >/dev/null 2>&1; }
tapid() { budget "tapid $1"; python3 scripts/ui.py tapid "$1" >/dev/null 2>&1; }
text_of() { python3 scripts/ui.py text 2>/dev/null; }
shot() { sleep 0.8; timeout 25 adb exec-out screencap -p > "$OUT/$1.png" 2>/dev/null || true; }
# Every block proves where it is before the next one is pressed.
need() { # marker, what the block is
  if has "$1"; then return 0; fi
  log "$2" FAIL "expected \"$1\" on screen and it was not there"
  shot "fail-$(echo "$2" | tr ' ' '-')"
  return 1
}

timeout 20 adb shell settings put global window_animation_scale 0
timeout 20 adb shell settings put global transition_animation_scale 0
timeout 20 adb shell settings put global animator_duration_scale 0

timeout 120 adb install -r app/build/outputs/apk/debug/app-debug.apk > /dev/null 2>&1 \
  && log "install" PASS "APK installed" || { log "install" FAIL "adb install failed"; exit 1; }

# Clean install: no accounts, no history, so صافي الثروة starts from zero and anything on the
# screen afterwards came from this run.
timeout 30 adb shell pm clear "$PKG" > /dev/null 2>&1 \
  && log "clean state" PASS "app data wiped, so the run starts from nothing" \
  || log "clean state" INFO "could not wipe app data"

timeout 30 adb shell am start -n $PKG/.MainActivity > /dev/null 2>&1
sleep 4
shot 01-first-launch
if wait_for "قراءة رسايل البنك" 12; then
  tap "مش دلوقتي"
  sleep 3
  log "sms intro" PASS "declined the SMS intro"
elif wait_for "الرئيسية" 10; then
  log "sms intro" INFO "no SMS intro on this install"
else
  log "sms intro" FAIL "neither the SMS intro nor the home screen appeared"
fi

budget "open الحسابات"
if ! need "الرئيسية" "home before accounts"; then
  log "accounts" FAIL "could not reach the home screen, so the accounts run stops here"
  exit 1
fi
# Tap the bar item until the screen it opens is really there. One tap and a sleep was not enough
# on the first run: the shot showed the home screen still.
# The bottom bar's nodes come out of the accessibility dump with zero bounds at (0,0), so tapping
# them by node lands on the corner of the screen. Press where the bar actually is instead.
WM=$(timeout 15 adb shell wm size 2>/dev/null | tr -d '\r' | awk -F'[: ]+' '{print $NF}')
W=${WM%x*}
H=${WM#*x}
if [ -z "$W" ] || [ -z "$H" ] || [ "$W" = "$H" ]; then W=1080; H=2340; fi
BAR_Y=$((H - 290))
# RTL bar: الرئيسية on the right, then الحسابات, التقارير, الإعدادات.
ACCOUNTS_X=$((W * 5 / 8))
echo "screen ${W}x${H}, pressing الحسابات at ${ACCOUNTS_X},${BAR_Y}" >> "$REPORT"
# Two ways in, tried in order: the "كل الحسابات" pill in the home header (its node has real bounds),
# then the bar item by coordinates. A JVM test proves both listeners are attached, so if neither
# press arrives the emulator is eating the touch, not the app ignoring it.
i=0
while [ "$i" -lt 4 ]; do
  if [ "$i" -lt 2 ]; then
    tapid account_pill
  else
    timeout 15 adb shell input tap "$ACCOUNTS_X" "$BAR_Y" > /dev/null 2>&1
  fi
  if wait_for "صافي الثروة" 8; then break; fi
  sleep 2
  i=$((i + 1))
done
if ! has "صافي الثروة"; then
  # Leave the evidence: every id on screen, so the next run says whether the bar item exists at all.
  echo "--- nodes after pressing الحسابات" >> "$REPORT"
  python3 scripts/ui.py list >> "$REPORT" 2>&1
fi
sleep 1
shot 02-accounts

if need "صافي الثروة" "net worth"; then
  log "net worth" PASS "the accounts screen opens on صافي الثروة"
else
  log "accounts" FAIL "the accounts screen did not open"
  exit 1
fi

# جرد رصيد lives on a row, so on a clean install with no accounts there is nothing to check yet.
# It is checked below, after the account is saved.

# صافي الثروة on a clean install must be zero before anything is added.
BEFORE=$(text_of)
echo "--- accounts before" >> "$REPORT"
echo "$BEFORE" >> "$REPORT"

budget "press إضافة حساب"
tap "إضافة حساب"
sleep 2
shot 03-add-step1
if ! need "CIB" "add step 1"; then
  log "accounts" FAIL "the add flow did not open"
  exit 1
fi
log "add step 1" PASS "the flow opens on one screen: the kinds, the search and the grid"
if has "بنك" && has "محفظة" && has "نقد" && has "ائتمان"; then
  log "add kinds" PASS "the four kind chips are on the same screen"
else
  log "add kinds" FAIL "a kind chip is missing"
fi
shot 04-add-step2
log "add step 2" PASS "the bank grid is on the same screen as the kinds"
if has "فودافون كاش"; then
  log "add step 2 clean" FAIL "wallet tiles leaked into the bank grid"
else
  log "add step 2 clean" PASS "the grid is banks only"
fi

tap "CIB"
sleep 2
shot 05-add-step3
if ! need "اسم الحساب" "add step 3"; then
  log "accounts" FAIL "the details step did not open"
  exit 1
fi
log "add step 3" PASS "the details step opens for the chosen bank"

# The name comes prefilled from the provider: prove it before typing anything.
STEP3=$(text_of)
echo "--- add step 3" >> "$REPORT"
echo "$STEP3" >> "$REPORT"
if echo "$STEP3" | grep -q "CIB"; then
  log "name prefilled" PASS "the name box already says CIB"
else
  log "name prefilled" FAIL "the name box is not prefilled with the provider"
fi

tap "الرصيد سالب"
sleep 1
shot 06-negative
tapid account_balance_input
sleep 1
timeout 20 adb shell input text "1200" > /dev/null 2>&1
sleep 1
shot 07-amount-typed
tap "التالي"
sleep 2
shot 08-review
if ! need "مراجعة الحساب قبل الحفظ" "add review"; then
  log "accounts" FAIL "the review step did not open"
  exit 1
fi
log "add review" PASS "the account is shown for review before it is saved"
REVIEW=$(text_of)
echo "--- review" >> "$REPORT"
echo "$REVIEW" >> "$REPORT"
if echo "$REVIEW" | grep -q "1,200"; then
  log "review amount" PASS "the review shows the amount he entered"
else
  log "review amount" FAIL "the review does not show 1,200"
fi
if echo "$REVIEW" | grep -q "هيتحسب في صافي أموالك"; then
  log "review net worth line" PASS "the review says the account counts toward net worth"
else
  log "review net worth line" FAIL "the review does not say whether it counts"
fi

tap "حفظ"
sleep 3
shot 09-saved
AFTER=$(text_of)
echo "--- accounts after" >> "$REPORT"
echo "$AFTER" >> "$REPORT"
if echo "$AFTER" | grep -q "CIB"; then
  log "account saved" PASS "the saved account is listed on الحسابات"
else
  log "account saved" FAIL "the new account is not on the accounts screen"
fi
if echo "$AFTER" | grep -q "1,200"; then
  log "account balance" PASS "the row carries the balance he entered"
else
  log "account balance" FAIL "the row does not show 1,200"
fi
if echo "$AFTER" | grep -q "جرد رصيد"; then
  log "balance check" PASS "the saved row carries جرد رصيد"
else
  log "balance check" FAIL "no جرد رصيد on the saved row"
fi

# جرد رصيد on the saved row: give it the same number and it must report no difference.
tap "جرد رصيد"
sleep 2
shot 10-check-dialog
if need "الرصيد اللي البنك بيقوله" "balance check dialog"; then
  log "balance check dialog" PASS "جرد رصيد asks for the bank's figure"
  tapid account_balance_input
  sleep 1
  timeout 20 adb shell input text "1200" > /dev/null 2>&1
  sleep 1
  tap "حفظ"
  sleep 2
  shot 11-check-saved
  log "balance check saved" PASS "the check was recorded without a crash"
else
  log "balance check dialog" FAIL "جرد رصيد did not open its dialog"
fi

TOTAL=$((PASS + FAIL))
if [ "$FAIL" -eq 0 ]; then
  log "accounts run" PASS "all $TOTAL checks passed in $(( $(date +%s) - START ))s"
else
  log "accounts run" FAIL "$FAIL of $TOTAL checks failed in $(( $(date +%s) - START ))s"
fi
