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

# --- the old build seeded on its own
accounts_screen
shot 01-seeded-accounts
BEFORE=$(python3 scripts/ui.py text)
{ echo "--- accounts as the old build left them"; echo "$BEFORE"; } >> "$OUT/report.txt"
FOUND=0
for name in نقدي "فودافون كاش" "اتصالات كاش" "CIB ديبت" "CIB كريديت" "العربي ديبت"; do
  echo "$BEFORE" | grep -q "$name" && FOUND=$((FOUND + 1))
done
if [ "$FOUND" -eq 6 ]; then
  log "old build seeded" PASS "the installed build put its six placeholder accounts on the phone"
else
  log "old build seeded" FAIL "only $FOUND of the six placeholder accounts were there to start from"
fi

# --- an account of his own, with a balance, on top
tap "إضافة حساب"; sleep 2
tap "CIB"; sleep 2
if need "اسم الحساب" "his own account"; then
  python3 scripts/ui.py tapfield 0 > /dev/null 2>&1
  timeout 20 adb shell input keyevent KEYCODE_MOVE_END > /dev/null 2>&1
  for i in 1 2 3 4 5 6 7 8 9 10; do timeout 15 adb shell input keyevent 67 > /dev/null 2>&1; done
  timeout 20 adb shell input text 'Bank%sMisr' > /dev/null 2>&1
  python3 scripts/ui.py tapfield 1 > /dev/null 2>&1
  timeout 20 adb shell input text '4411' > /dev/null 2>&1
  python3 scripts/ui.py tapfield 2 > /dev/null 2>&1
  timeout 20 adb shell input text '5000' > /dev/null 2>&1
  sleep 1
  tap "التالي"; sleep 2
  tap "حفظ"; sleep 3
  log "his account" INFO "a named account with a balance was added on top of the seeded ones"
else
  log "his account" FAIL "the account form did not open"
fi

# --- a transaction against it, so the ledger has something to lose
relaunch
entry_open; entry_digits 123; entry_to_category; tap "بقالة"; sleep 1; entry_save
sleep 2

accounts_screen
BEFORE_ACCOUNTS=$(python3 scripts/ui.py text)
{ echo "--- accounts before the upgrade"; echo "$BEFORE_ACCOUNTS"; } >> "$OUT/report.txt"
timeout 30 adb shell am start -n $PKG/.TransactionsActivity > /dev/null 2>&1
sleep 4
BEFORE_TX=$(python3 scripts/ui.py text | tr -d ',')
{ echo "--- transactions before the upgrade"; echo "$BEFORE_TX"; } >> "$OUT/report.txt"
BEFORE_ROWS=$(echo "$BEFORE_TX" | grep -o '[٠-٩]* معاملة' | head -1)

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
AFTER_ACCOUNTS=$(python3 scripts/ui.py text)
{ echo "--- accounts after the upgrade"; echo "$AFTER_ACCOUNTS"; } >> "$OUT/report.txt"

KEPT=0
for name in نقدي "فودافون كاش" "اتصالات كاش" "CIB ديبت" "CIB كريديت" "العربي ديبت" "Bank Misr"; do
  echo "$AFTER_ACCOUNTS" | grep -q "$name" && KEPT=$((KEPT + 1))
done
if [ "$KEPT" -eq 7 ]; then
  log "accounts survived" PASS "the six placeholders and his own account are all still listed"
else
  log "accounts survived" FAIL "only $KEPT of the seven accounts are still listed after the upgrade"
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
AFTER_ROWS=$(echo "$AFTER_TX" | grep -o '[٠-٩]* معاملة' | head -1)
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
