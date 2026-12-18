#!/usr/bin/env bash
# The upgrade path, end to end.
#
# The build he installed seeded six placeholder accounts by itself. This starts from that build,
# lets it seed, then puts a real account and a real transaction of his own on top, and installs the
# new build over it. Nothing of his may be lost or altered: not the account, not its balance, not
# the transaction, and the six placeholders are still there too because the new build does not
# touch accounts it did not create.
#
# OLD_APK: the build that seeds. NEW_APK: the build under test.
set -u
cd "$(dirname "$0")/.." || exit 1
OUT=${OUT:-out}
mkdir -p "$OUT"

OLD_APK=${OLD_APK:?the seeded build to start from}
NEW_APK=${NEW_APK:?the build under test}

# The shared opening installs $APK and does the first launch, so it starts from the old build.
APK="$OLD_APK"
source scripts/emu-head.sh

SEEDED="نقدي|فودافون كاش|اتصالات كاش|CIB ديبت|CIB كريديت|العربي ديبت"

accounts_screen() {
  timeout 30 adb shell am force-stop $PKG > /dev/null 2>&1
  timeout 30 adb shell am start -n $PKG/.AccountsActivity > /dev/null 2>&1
  sleep 4
}

# How many accounts the home pill says he has: the one number that does not depend on scrolling.
home_account_count() {
  relaunch
  python3 scripts/ui.py text 2>/dev/null \
    | python3 -c "import sys,re; s=sys.stdin.read().translate(str.maketrans('٠١٢٣٤٥٦٧٨٩','0123456789')); m=re.search(r'كل الحسابات \((\d+)\)', s); print(m.group(1) if m else '')"
}

# Every account name on the screen, not just the four that fit: the list scrolls, and a check that
# reads only the first screen calls six accounts four.
accounts_all_names() {
  local out="" i
  timeout 15 adb shell input swipe 540 700 540 1600 120 > /dev/null 2>&1
  sleep 1
  for i in 1 2 3 4 5; do
    out="$out $(python3 scripts/ui.py text 2>/dev/null)"
    timeout 15 adb shell input swipe 540 1600 540 950 300 > /dev/null 2>&1
    sleep 1
  done
  printf '%s' "$out"
}

# --- the old build seeded on its own
accounts_screen
shot 01-seeded-accounts
BEFORE=$(accounts_all_names)
{ echo "--- accounts as the old build left them"; echo "$BEFORE"; } >> "$OUT/report.txt"
SEEDED_COUNT=$(home_account_count)
if [ "$SEEDED_COUNT" = "6" ]; then
  log "old build seeded" PASS "the installed build put its six placeholder accounts on the phone"
else
  log "old build seeded" FAIL "the old build left $SEEDED_COUNT accounts, expected six"
fi

# --- an account of his own, with a balance, on top
tap "إضافة حساب"; sleep 2
if ! has "ابحث عن بنكك أو محفظتك"; then
  # The add button did not land on the provider grid. Open the form by name so the data path is
  # still proven, and say so: a screen that would not open is the walk's business, not this gate's.
  log "account form" INFO "the accounts screen's add button did not open the provider grid; opened the form by name"
  timeout 30 adb shell am start -n $PKG/.AddAccountActivity > /dev/null 2>&1
  sleep 3
fi
tap "CIB"; sleep 2
# The name field opens already filled with the provider name, so its hint never reaches the
# screen. The balance field is empty, so its hint is the honest marker for "the form is up".
if need "الرصيد الحالي" "his own account"; then
  { echo "--- account form"; python3 scripts/ui.py text; } >> "$OUT/report.txt"
  python3 scripts/ui.py tapfield 0 > /dev/null 2>&1
  clear_field
  timeout 20 adb shell input text 'Bank%sMisr' > /dev/null 2>&1
  python3 scripts/ui.py tapfield 1 > /dev/null 2>&1
  timeout 20 adb shell input text '4411' > /dev/null 2>&1
  python3 scripts/ui.py tapfield 2 > /dev/null 2>&1
  timeout 20 adb shell input text '5000' > /dev/null 2>&1
  sleep 1
  tap "التالي"; sleep 2
  tap "حفظ"; sleep 3
  log "his account" INFO "a named account with a balance was added on top of the seeded ones"
  # The list scrolls and the six seeded accounts push his own past the fold, so read it the way
  # a person would rather than only the first screen.
  accounts_screen
  if echo "$(accounts_all_names)" | grep -q "Bank Misr"; then
    log "his account listed" PASS "his own account is on the accounts screen with the seeded ones"
  else
    log "his account listed" FAIL "his own account was not saved on top of the seeded ones"
  fi
else
  log "his account" FAIL "the account form did not open"
fi

# --- a transaction against his own account, so the ledger has something to lose and the six
# placeholders stay untouched. An expense parked on cash would make cash his, and the cleanup
# would rightly keep it, which is not the thing this gate is proving.
relaunch
entry_open
python3 scripts/ui.py tapid entry_from_chip > /dev/null 2>&1; sleep 2
tap "Bank Misr"; sleep 2
if has "Bank Misr"; then
  log "entry account" PASS "the entry is pointed at his own account, so the six stay untouched"
else
  log "entry account" FAIL "the entry would not take his own account; the expense is going somewhere else"
fi
entry_digits 123; entry_to_category; tap "بقالة"; sleep 1; entry_save
sleep 2

accounts_screen
BEFORE_ACCOUNTS=$(accounts_all_names)
{ echo "--- accounts before the upgrade"; echo "$BEFORE_ACCOUNTS"; } >> "$OUT/report.txt"
timeout 30 adb shell am start -n $PKG/.TransactionsActivity > /dev/null 2>&1
sleep 4
BEFORE_TX=$(python3 scripts/ui.py text | tr -d ',')
{ echo "--- transactions before the upgrade"; echo "$BEFORE_TX"; } >> "$OUT/report.txt"
BEFORE_ROWS=$(echo "$BEFORE_TX" | python3 -c "import sys,re; s=sys.stdin.read(); m=re.search(r'([٠-٩]+)\s*معاملة', s); print(m.group(1) if m else '')")

# --- the new build goes on top of it, the way an update arrives
timeout 240 adb install -r "$NEW_APK" >> "$OUT/report.txt" 2>&1 \
  && log "upgrade install" PASS "the new build installed over the old one without uninstalling" \
  || log "upgrade install" FAIL "the new build did not install over the old one"
sleep 3
timeout 30 adb shell am start -n $PKG/.MainActivity > /dev/null 2>&1
sleep 5
shot 02-home-after-upgrade

accounts_screen
shot 03-accounts-after-upgrade
AFTER_ACCOUNTS=$(accounts_all_names | tr -d ',')
{ echo "--- accounts after the upgrade"; echo "$AFTER_ACCOUNTS"; } >> "$OUT/report.txt"

UPGRADED_COUNT=$(home_account_count)
if [ "$UPGRADED_COUNT" = "7" ]; then
  log "accounts survived" PASS "the six placeholders and his own account are all still there after the upgrade"
else
  log "accounts survived" FAIL "the home pill says $UPGRADED_COUNT accounts after the upgrade, expected seven"
fi
if echo "$AFTER_ACCOUNTS" | grep -q "Bank Misr"; then
  log "his account named" PASS "his own account is still listed by name"
else
  log "his account named" FAIL "his own account is not on the accounts screen after the upgrade"
fi
if echo "$AFTER_ACCOUNTS" | grep -q "٥٠٠٠.٠٠\|5000.00"; then
  log "balance survived" PASS "his account still carries the balance he gave it"
else
  log "balance survived" FAIL "his account lost its balance in the upgrade"
fi

timeout 30 adb shell am start -n $PKG/.TransactionsActivity > /dev/null 2>&1
sleep 4
shot 04-transactions-after-upgrade
AFTER_TX=$(python3 scripts/ui.py text | tr -d ',')
{ echo "--- transactions after the upgrade"; echo "$AFTER_TX"; } >> "$OUT/report.txt"
AFTER_ROWS=$(echo "$AFTER_TX" | python3 -c "import sys,re; s=sys.stdin.read(); m=re.search(r'([٠-٩]+)\s*معاملة', s); print(m.group(1) if m else '')")
if [ -n "$BEFORE_ROWS" ] && [ "$BEFORE_ROWS" = "$AFTER_ROWS" ]; then
  log "ledger survived" PASS "the same number of transactions is there after the upgrade ($AFTER_ROWS)"
else
  log "ledger survived" FAIL "the ledger changed across the upgrade ($BEFORE_ROWS -> $AFTER_ROWS)"
fi
if echo "$AFTER_TX" | grep -q "١٢٣.٠٠\|123.00"; then
  log "transaction survived" PASS "the transaction recorded before the upgrade is still listed"
else
  log "transaction survived" FAIL "the transaction recorded before the upgrade is gone"
fi

timeout 25 adb logcat -d > "$OUT/crash.txt" 2>/dev/null || true
if grep -q "FATAL EXCEPTION" "$OUT/crash.txt"; then
  log "upgrade crash" FAIL "the new build crashed on top of the old data"
else
  log "upgrade crash" PASS "no crash after the upgrade"
fi

# --- the cleanup he approved: offered once, previewed, then only the six go
accounts_screen
shot 05-leftovers-row
if echo "$(accounts_all_names)" | grep -q "شوفهم وقرر"; then
  log "leftovers offered" PASS "the accounts screen offers the placeholder cleanup"
  tap "شوفهم وقرر"; sleep 2
  shot 06-leftovers-preview
  PREVIEW=$(python3 scripts/ui.py text)
  { echo "--- leftovers preview"; echo "$PREVIEW"; } >> "$OUT/report.txt"
  NAMED=0
  for name in نقدي "فودافون كاش" "اتصالات كاش" "CIB ديبت" "CIB كريديت" "العربي ديبت"; do
    echo "$PREVIEW" | grep -q "$name" && NAMED=$((NAMED + 1))
  done
  if [ "$NAMED" -eq 6 ]; then
    log "leftovers preview" PASS "the preview names exactly the six placeholders"
  else
    log "leftovers preview" FAIL "the preview named $NAMED of the six placeholders"
  fi
  if echo "$PREVIEW" | grep -q "Bank Misr"; then
    log "leftovers preview safe" FAIL "his own account is in the removal list"
  else
    log "leftovers preview safe" PASS "his own account is not in the removal list"
  fi
  tap "امسح دول"; sleep 3
  shot 07-leftovers-done
  DONE=$(python3 scripts/ui.py text)
  { echo "--- leftovers result"; echo "$DONE"; } >> "$OUT/report.txt"
  tap "تمام" > /dev/null 2>&1 || true; sleep 2
  accounts_screen
  shot 08-accounts-after-cleanup
  AFTER_CLEAN=$(accounts_all_names | tr -d ',')
  { echo "--- accounts after the cleanup"; echo "$AFTER_CLEAN"; } >> "$OUT/report.txt"
  LEFT=0
  for name in نقدي "فودافون كاش" "اتصالات كاش" "CIB ديبت" "CIB كريديت" "العربي ديبت"; do
    echo "$AFTER_CLEAN" | grep -q "$name" && LEFT=$((LEFT + 1))
  done
  if [ "$LEFT" -eq 0 ]; then
    log "leftovers removed" PASS "all six placeholders are gone from the accounts screen"
  else
    log "leftovers removed" FAIL "$LEFT of the six placeholders are still listed"
  fi
  if echo "$AFTER_CLEAN" | grep -q "Bank Misr"; then
    log "his account kept" PASS "his own account survived the cleanup"
  else
    log "his account kept" FAIL "the cleanup took his own account"
  fi
  CLEAN_COUNT=$(home_account_count)
  if [ "$CLEAN_COUNT" = "1" ]; then
    log "cleanup count" PASS "the home pill counts one account after the cleanup, his own"
  else
    log "cleanup count" FAIL "the home pill counts $CLEAN_COUNT accounts after the cleanup, expected one"
  fi
  timeout 30 adb shell am start -n $PKG/.TransactionsActivity > /dev/null 2>&1
  sleep 4
  AFTER_CLEAN_TX=$(python3 scripts/ui.py text | tr -d ',')
  { echo "--- transactions after the cleanup"; echo "$AFTER_CLEAN_TX"; } >> "$OUT/report.txt"
  if echo "$AFTER_CLEAN_TX" | grep -q "١٢٣.٠٠\|123.00"; then
    log "ledger kept" PASS "his transaction is still there after the cleanup"
  else
    log "ledger kept" FAIL "the cleanup touched his ledger"
  fi
  if has "شوفهم وقرر"; then
    log "cleanup once" FAIL "the placeholder row is still offering itself after being answered"
  else
    log "cleanup once" PASS "the question is answered and does not come back"
  fi
else
  log "leftovers offered" FAIL "the accounts screen did not offer the placeholder cleanup"
fi
