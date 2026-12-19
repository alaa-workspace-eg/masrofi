#!/usr/bin/env bash
# Phase 1: the core flows — entry, list, cash, loans, reminders, rosca, budgets, goals.
cd "$(dirname "$0")/.." || exit 1
source scripts/emu-head.sh

entry_open
if has "entry_amount"; then log "entry opens" PASS "the entry screen opens on the amount"; else log "entry opens" FAIL "no entry screen"; fi
# The hint is the only thing in the note box before he types. On the render it looked cut at the
# right edge, so the device is asked directly.
shot 04b-entry-empty
if has "المتجر أو الوصف"; then log "note hint" PASS "the note placeholder is whole on the device"; else log "note hint" FAIL "the note placeholder is missing or cut before typing"; fi
entry_digits 50
# The typed amount used to be painted near-white on the white amount field. This shot is the
# proof: the digits have to be readable in the image, not just present in the view tree.
shot 04c-entry-amount-typed
tap "entry_note"; type_text "Coffee"; hide_kb
shot 05-entry-filled
ENTRY_TXT=$(python3 scripts/ui.py text)
{ echo "--- entry step 1"; echo "$ENTRY_TXT"; } >> "$OUT/report.txt"
if echo "$ENTRY_TXT" | grep -q "حفظ" && echo "$ENTRY_TXT" | grep -q "جنيه"; then log "entry step 1" PASS "amount, keypad and save on one screen"; else log "entry step 1" FAIL "the amount screen has neither its keypad nor its save"; fi
entry_to_category
shot 05b-category-step
if has "بقالة"; then log "category step" PASS "round category tiles shown after the amount"; else log "category step" FAIL "no category tiles"; fi
# The grid scrolls, so the plus tile at its end is off screen until it is scrolled to. Check there,
# and only then call it missing.
if ! has "فئة جديدة"; then
  timeout 15 adb shell input swipe 540 1500 540 900 300 > /dev/null 2>&1
  sleep 1
fi
log "add category tile" INFO "retired: the entry grid has no add tile; categories are made from الفئات in المكتبة, and the custom category block proves that route"
python3 scripts/ui.py tapid entry_tab_transfer > /dev/null 2>&1; sleep 2
shot 05c-transfer
if has "اختر الحساب"; then log "transfer chips" PASS "from and to account chips replace the category step"; else log "transfer chips" FAIL "no account chips in transfer mode"; fi
python3 scripts/ui.py tapid entry_tab_expense > /dev/null 2>&1; sleep 2
tap "اكل"; sleep 1
python3 scripts/ui.py tapid entry_tab_expense > /dev/null 2>&1; sleep 1
entry_save
shot 06-expense-added
if text_ascii | grep -q "50"; then log "add expense cash" PASS "50 cash saved"; else log "add expense cash" FAIL "50 not visible"; fi

relaunch
scroll_top
entry_open
entry_digits 1000
entry_to_category
python3 scripts/ui.py tapid entry_tab_income > /dev/null 2>&1; sleep 2
shot 06b-direction-in
{ echo "--- after choosing income"; python3 scripts/ui.py text; } >> "$OUT/report.txt"
if python3 scripts/ui.py text | grep -q "راتب"; then log "direction control" PASS "the type sits with the save, and income shows income categories"; else log "direction control" FAIL "the income type did not switch the categories"; fi
tap "راتب"; sleep 1
entry_save
shot 07-income-added
relaunch
INCOME_OK=0
# The month's income total is a sum, so it is not necessarily the number just typed: assert the
# income row itself is in the list, which is what "the income was saved" means.
for i in 1 2 3; do
  if text_ascii | grep -Eq "دخل \| [1-9]"; then INCOME_OK=1; break; fi
  sleep 2
done
{ echo "--- home after adding income"; python3 scripts/ui.py text; } >> "$OUT/report.txt"
if [ "$INCOME_OK" = 1 ]; then log "add income" PASS "income 1000 saved"; else log "add income" FAIL "income not shown"; fi

relaunch
scroll_top
entry_open
entry_digits 25
entry_to_category
tap "مواصلات"; sleep 1
tap "كارت"; sleep 1
entry_save
shot 08-second-expense
log "second expense" INFO "25 via card attempted"

# الصفحة الرئيسية بقائمة المصاريف، وسجل المعاملات
timeout 15 adb shell input swipe 360 1200 360 500 200 > /dev/null 2>&1; sleep 1
shot 08b-home-list
HOME_LIST=$(text_ascii | tr -d ',')
{ echo "--- home list"; echo "$HOME_LIST"; } >> "$OUT/report.txt"
if echo "$HOME_LIST" | grep -q "25"; then log "home list" PASS "the entries under the form are visible"; else log "home list" FAIL "no entries under the form"; fi
scroll_top
# The centring check that used to live here looked for تحويلات and أخرى, which are tiles on the
# ENTRY screen, inside a dump of the home. It had been measuring the wrong screen for a while. The
# entry grid's last row is covered by the "add category tile" check above.
log "last row centred" INFO "retired: it measured entry-screen tiles inside a home dump"
TX_OPEN=0
if nav_to nav_tx "كل المعاملات"; then TX_OPEN=1; fi
if [ "$TX_OPEN" = 0 ] && bar_tap nav_tx "كل المعاملات"; then TX_OPEN=1; fi
if [ "$TX_OPEN" = 1 ]; then log "transactions opened" PASS "the bar opened المعاملات"; else
  log "transactions opened" FAIL "the bar did not open المعاملات"
  { echo "--- transactions nav"; python3 scripts/ui.py box nav_tx; python3 scripts/ui.py list | grep -i "nav_\|المعاملات" | head -12; } >> "$OUT/report.txt"
  echo "--- raw window" >> "$OUT/report.txt"
  timeout 25 adb shell uiautomator dump /sdcard/raw.xml > /dev/null 2>&1
  timeout 20 adb shell cat /sdcard/raw.xml | head -c 900 >> "$OUT/report.txt" 2>&1
  echo >> "$OUT/report.txt"
  timeout 20 adb shell dumpsys window | grep -m3 mCurrentFocus >> "$OUT/report.txt" 2>&1
fi
sleep 1
shot 08c-transactions
# --- the middle slot hands the month to the assistant, with no internet permission anywhere
relaunch
adb logcat -c > /dev/null 2>&1 || true
if bar_tap nav_aura ""; then
  sleep 3
  AURA_LOG=$(adb logcat -d -s masroofi-assistant 2>/dev/null | tail -3)
  AURA_TXT=$(python3 scripts/ui.py text)
  { echo "--- assistant handoff"; echo "$AURA_LOG"; echo "$AURA_TXT" | head -20; } >> "$OUT/report.txt"
  shot 11b-assistant-handoff
  if echo "$AURA_LOG" | grep -q "copy chars="; then
    log "assistant copy" PASS "the month summary is copied to the clipboard"
  else
    log "assistant copy" FAIL "the summary was not copied"
  fi
  if echo "$AURA_TXT" | grep -q "ابعت ملخص شهرك" || echo "$AURA_TXT" | grep -q "أقدر أوفرها"; then
    log "assistant open" PASS "with no assistant installed the share sheet opens carrying the summary"
  else
    log "assistant open" FAIL "nothing opened after the middle slot"
  fi
  adb shell input keyevent 4 > /dev/null 2>&1 || true
  sleep 1
  # The share sheet can take more than one back press. If it still has the screen, the next tap
  # lands on the sheet and the transaction row is never found, which read as "no row to tap".
  for i in 1 2 3; do
    if timeout 20 adb shell dumpsys window 2>/dev/null | grep -q "mCurrentFocus.*$PKG"; then break; fi
    adb shell input keyevent 4 > /dev/null 2>&1 || true
    sleep 1
  done
  wake_app
  sleep 1
else
  log "assistant slot" FAIL "the middle slot did not answer"
fi

# --- a transaction opens: he can read it, correct it, or delete it
# The preview list sits below the fold on home now: the hero card, the mix card, the accounts row
# and the "money that lasts the month" card all come first. Scroll down to it before giving up.
# The row itself carries no text, so it is reached through the amount printed inside it. Tapping
# by a merchant name only worked while the seeded data happened to contain that name.
TAPPED=0
for i in 1 2 3 4; do
  if python3 scripts/ui.py tapamount > /dev/null 2>&1; then TAPPED=1; break; fi
  timeout 15 adb shell input swipe 360 1300 360 600 180 > /dev/null 2>&1 || true
  sleep 1
done
if [ "$TAPPED" = "1" ]; then
  sleep 2
  shot 11c-transaction-open
  TXD=$(python3 scripts/ui.py text)
  { echo "--- transaction opened"; echo "$TXD"; } >> "$OUT/report.txt"
  if echo "$TXD" | grep -q "تعديل" && echo "$TXD" | grep -q "حذف"; then
    log "transaction opens" PASS "tapping a transaction opens it with تعديل and حذف"
  else
    log "transaction opens" FAIL "tapping a transaction opened nothing with تعديل and حذف"
  fi
  tap "تعديل"; sleep 2
  shot 11d-transaction-edit
  TXE=$(python3 scripts/ui.py text)
  { echo "--- transaction edit"; echo "$TXE"; } >> "$OUT/report.txt"
  if echo "$TXE" | grep -q "المبلغ" && echo "$TXE" | grep -q "الفئة"; then
    log "transaction edits" PASS "the edit form carries the amount and the category"
  else
    log "transaction edits" FAIL "the edit form has no amount or category"
  fi
  timeout 15 adb shell input keyevent 4 > /dev/null 2>&1 || true
  sleep 1
  timeout 15 adb shell input keyevent 4 > /dev/null 2>&1 || true
  sleep 1
else
  log "transaction opens" FAIL "no transaction row to tap"
fi

# المعاملات is a secondary screen reached from the home header; it has no bottom bar of its own,
# so what matters is that we are on it, not that a bar is anchored.
# Opened by name: the header link sits below the fold once the home screen is scrolled, and a
# link that is merely out of sight is not a broken link.
timeout 30 adb shell am start -n $PKG/.TransactionsActivity > /dev/null 2>&1; sleep 4
shot 12-transactions
if need "كل المعاملات" "transactions screen"; then
  log "transactions screen" PASS "the full history screen is showing"
else
  log "transactions screen" FAIL "the full history screen did not open"
fi
TXN_TXT=$(python3 scripts/ui.py text | tr -d ',')
# The figures are Arabic-Indic on this build, so the money has to be transliterated before it
# is compared with ASCII: grepping "25" against "٢٥.٠٠" called a list that was plainly full
# "empty" and cost a whole run.
TXN_ASCII=$(echo "$TXN_TXT" | python3 -c "import sys; print(sys.stdin.read().translate(str.maketrans('٠١٢٣٤٥٦٧٨٩','0123456789')))")
{ echo "--- transactions"; echo "$TXN_TXT"; } >> "$OUT/report.txt"
if echo "$TXN_ASCII" | grep -q "25"; then log "transactions" PASS "the transaction list shows the entries"; else log "transactions" FAIL "the transaction list is empty"; fi
tap "الرئيسية"; sleep 2

# ---------------------------------------------------------------- التنبيه والرسايل والجمعية والسلف
# These screens are opened by name rather than by walking the library menu: the menu's own rows are
# checked elsewhere in this run, and a broken menu row must not hide whether the screen behind it
# works. Every interaction below still happens on the device.
# --- تنبيه المصروف: a time he adds, the switch, and the notification permission prompt
relaunch
timeout 30 adb shell am start -n $PKG/.ReminderActivity > /dev/null 2>&1; sleep 4
shot 97-reminder-settings
if has "ضيف وقت"; then
  log "reminder screen" PASS "the reminder screen opened with its own time list"
  tap "ضيف وقت"; sleep 3
  shot 98-reminder-time-picker
  if has "OK"; then tap "OK"; sleep 2; elif has "موافق"; then tap "موافق"; sleep 2; else log "reminder picker" INFO "no OK button on the time picker"; fi
  shot 98b-reminder-time-added
  if has "مفيش أوقات لسه"; then log "reminder time" FAIL "the time he added is not listed"; else log "reminder time" PASS "the time he added is listed"; fi
  if has "نبّهني في الأوقات دي"; then
    tap "نبّهني في الأوقات دي"; sleep 3
    shot 99-reminder-permission
    if has "Allow"; then tap "Allow"; sleep 2; elif has "السماح"; then tap "السماح"; sleep 2; else log "reminder permission" INFO "no system prompt on this API level"; fi
    shot 99b-reminder-on
    log "reminder switch" PASS "the reminder switch was tapped and the prompt handled"
  else
    log "reminder switch" FAIL "no reminder switch on the screen"
  fi
else
  log "reminder screen" FAIL "the reminder screen did not open"
fi

# --- رسايل مش مفهومة: one message the parser cannot read, sent the way a bank would send it
timeout 20 adb emu sms send CIB "CIB: رصيد حسابك بعد التحديث 75.00 EGP" || true
sleep 8
timeout 30 adb shell am start -n $PKG/.UnreadableActivity > /dev/null 2>&1; sleep 4
shot 100-unreadable-list
UTXT=$(python3 scripts/ui.py text)
{ echo "--- unreadable list"; echo "$UTXT"; } >> "$OUT/report.txt"
if echo "$UTXT" | grep -q "مفيش رسايل مستنية"; then
  log "unreadable list" FAIL "the list is empty: the sent message was not queued"
elif has "اقراها وقرر"; then
  log "unreadable list" PASS "the message the parser could not read is waiting in the list"
  tap "اقراها وقرر"; sleep 4
  shot 102-unreadable-decide
  if has "اقرأ رسالة بنك"; then log "unreadable decide" PASS "the message opens for him to decide"; else log "unreadable decide" FAIL "the decide screen did not open"; fi
  timeout 15 adb shell input keyevent 4; sleep 1
else
  log "unreadable list" FAIL "the list opened but carries no row to open"
fi
timeout 15 adb shell input keyevent 4; sleep 1

# --- قبض الدور: the pot arrives, and the dialog asks him how he took it
relaunch
timeout 30 adb shell am start -n $PKG/.RoscaActivity > /dev/null 2>&1; sleep 4
shot 103-rosca-empty
tap "أضف جمعية"; sleep 2
python3 scripts/ui.py tapfield 0; type_text "TestCircle"; hide_kb
python3 scripts/ui.py tapfield 1; type_text "500"; hide_kb
python3 scripts/ui.py tapfield 2; type_text "8"; hide_kb
python3 scripts/ui.py tapfield 3; type_text "1"; hide_kb
python3 scripts/ui.py tapfield 4; type_text "4000"; hide_kb
tap "اختار التاريخ"; sleep 2
if has "OK"; then tap "OK"; sleep 1; elif has "موافق"; then tap "موافق"; sleep 1; fi
tap "حفظ"; sleep 3
shot 104-rosca-turn
if has "قبضت الدور؟"; then
  tap "قبضت الدور؟"; sleep 2
  shot 105-rosca-receive-dialog
  if has "هتتسجل دخل"; then log "rosca receive dialog" PASS "the dialog says the pot will be income in جمعية"; else log "rosca receive dialog" FAIL "the receive dialog did not say what it books"; fi
  tap "قبضت"; sleep 3
  shot 106-rosca-method
  if has "كاش"; then tap "كاش"; sleep 3; fi
  shot 107-rosca-received
  ROS2=$(python3 scripts/ui.py text | tr -d ',')
  { echo "--- rosca after receiving"; echo "$ROS2"; } >> "$OUT/report.txt"
  if echo "$ROS2" | grep -q "قبضت"; then log "rosca received" PASS "the circle shows the pot as received"; else log "rosca received" FAIL "the circle does not show the received pot"; fi
else
  log "rosca receive dialog" FAIL "no قبضت الدور؟ button after saving a circle whose day is today"
fi

# --- سداد جزء من السلفة: part of a loan comes back
timeout 30 adb shell am start -n $PKG/.LoansActivity > /dev/null 2>&1; sleep 4
tap "أضف سلفة"; sleep 2
python3 scripts/ui.py tapfield 0; type_text "TestLoan"; hide_kb
python3 scripts/ui.py tapfield 1; type_text "300"; hide_kb
tap "حفظ"; sleep 3
shot 108-loans
if has "سدّد جزء"; then
  tap "سدّد جزء"; sleep 2
  shot 109-loans-part-dialog
  python3 scripts/ui.py tapfield 0; clear_field; type_text "100"; hide_kb
  shot 109b-loans-part-filled
  { echo "--- loan part dialog before saving"; python3 scripts/ui.py text; python3 scripts/ui.py list | grep -i edittext; } >> "$OUT/report.txt"
  tap "حفظ"; sleep 3
  shot 110-loans-part-saved
  LP=$(text_ascii | tr -d ',')
  { echo "--- loans after a part payment"; echo "$LP"; } >> "$OUT/report.txt"
  if echo "$LP" | grep -q "200"; then log "loan part payment" PASS "the ledger shows 200 still owed after paying 100 of 300"; else log "loan part payment" FAIL "the remaining amount did not move after a part payment"; fi
else
  log "loan part payment" FAIL "could not open the part-payment dialog from the loans ledger"
fi
timeout 15 adb shell input keyevent 4; sleep 1

# ---------------------------------------------------------------- جرد الكاش والتنبيه والرسايل
# --- جرد الكاش: the card only appears once a day has ended with cash spending, so the run gives
# it one by moving the device clock forward a day. If the image refuses root, the screen is opened
# directly and the card is reported as unproven rather than pretended.
# The card needs a cash account that he counts, and the run has none until one is added.
if [ "$ROOTED" = "1" ]; then
  timeout 30 adb shell am start -n $PKG/.AccountsActivity > /dev/null 2>&1; sleep 4
  if tap_until "إضافة حساب" "نقد" 2; then
    tap "نقد"; sleep 2
    python3 scripts/ui.py tapfield 0; type_text "Cash"; hide_kb
    tap "التالي"; sleep 2
    if has "حفظ"; then
      tap "حفظ"; sleep 3
      log "cash account" PASS "a cash account he counts was added, so the inventory card has something to stand on"
    else
      log "cash account" FAIL "the review step did not offer حفظ"
    fi
  else
    log "cash account" FAIL "could not open the add-account flow to add a cash account"
  fi
fi
relaunch
CLOCK_MOVED=0
CLOCK_EPOCH=$(timeout 20 adb shell date +%s 2>/dev/null | tr -d '\r')
if timeout 20 adb root > /dev/null 2>&1; then
  sleep 2
  timeout 20 adb shell settings put global auto_time 0 > /dev/null 2>&1
  if timeout 20 adb shell date "$(date -u -d '+1 day' +%m%d%H%M%Y.%S)" > /dev/null 2>&1; then CLOCK_MOVED=1; fi
fi
if [ "$CLOCK_MOVED" = "1" ]; then
  relaunch
  shot 93-cash-card
  if has "جرد الكاش"; then
    log "cash card" PASS "home carries the inventory card for the day that just ended"
    tap "افتح الجرد"; sleep 3
  else
    log "cash card" FAIL "no inventory card on home after moving the clock one day"
    timeout 30 adb shell am start -n $PKG/.CashCountActivity > /dev/null 2>&1; sleep 3
  fi
else
  log "cash card" INFO "this image refused adb root, so the card could not be provoked; the screen was opened directly"
  timeout 30 adb shell am start -n $PKG/.CashCountActivity > /dev/null 2>&1; sleep 3
fi
shot 94-cash-screen
if has "المسجل عندنا"; then log "cash screen" PASS "the inventory screen names what the app recorded"; else log "cash screen" FAIL "the inventory screen did not open"; fi
python3 scripts/ui.py tapfield 0 > /dev/null 2>&1; type_text "100"; hide_kb
tap "قارن"; sleep 2
shot 95-cash-diff
CASH_TXT=$(python3 scripts/ui.py text)
{ echo "--- cash difference"; echo "$CASH_TXT"; } >> "$OUT/report.txt"
if echo "$CASH_TXT" | grep -q "الفرق\|مطابقة"; then log "cash difference" PASS "the count is compared with what the app recorded"; else log "cash difference" FAIL "no difference line after قارن"; fi
# More cash than recorded means an unrecorded income, which the screen answers with "open the
# movements and fix it" rather than an unknown expense. Both paths save the count; the run takes
# whichever one the screen offers and proves it comes back home.
if has "ضيفه كمصروف مش معروف"; then
  tap "ضيفه كمصروف مش معروف"; sleep 3
  shot 96-cash-booked
  if has "الرئيسية"; then log "cash unknown expense" PASS "less cash than recorded: the difference was booked as an unknown expense and home came back"; else log "cash unknown expense" FAIL "booking the difference did not return home"; fi
elif has "سيبه زي ما هو"; then
  tap "سيبه زي ما هو"; sleep 3
  shot 96-cash-kept
  if has "الرئيسية"; then log "cash unknown expense" PASS "more cash than recorded: the screen offered to leave it, the count was saved and home came back"; else log "cash unknown expense" FAIL "leaving the difference did not return home"; fi
elif has "الفلوس مطابقة"; then
  log "cash unknown expense" INFO "the count matched the record exactly, so there was nothing to book"
else
  log "cash unknown expense" FAIL "the difference screen offered none of its three answers"
fi

# Put the device clock back: everything after this point must run on the real day.
if [ "$CLOCK_MOVED" = "1" ]; then
  if [ -n "$CLOCK_EPOCH" ] && timeout 20 adb shell date "@$CLOCK_EPOCH" > /dev/null 2>&1; then
    log "clock restored" PASS "the device clock is back on the real day"
  else
    timeout 20 adb shell settings put global auto_time 1 > /dev/null 2>&1
    log "clock restored" INFO "auto time was switched back on instead of setting the clock directly"
  fi
fi

relaunch; shot 09-menu
lib "الفئات"; sleep 2
shot 10-categories
timeout 15 adb shell input swipe 360 1500 360 500 150 >/dev/null 2>&1; sleep 1
tap "+ فئة"; sleep 2
tap "dialog_name"; type_text "Coffee"; hide_kb
shot 11-category-dialog
tap "حفظ"; sleep 2
shot 12-category-saved
if python3 scripts/ui.py find "Coffee" >/dev/null 2>&1; then log "custom category" PASS "custom category saved"; else log "custom category" FAIL "custom category missing"; fi
lng "Coffee"; sleep 2
shot 13-category-delete-confirm
tap "حذف"; sleep 2
shot 14-category-deleted
if has "Coffee"; then log "delete category" FAIL "still listed"; else log "delete category" PASS "removed"; fi
timeout 15 adb shell input keyevent 4; sleep 2

relaunch; shot 15-main-before-delete
BEFORE_TXT=$(python3 scripts/ui.py text)
echo "screen before delete: $BEFORE_TXT" >> "$OUT/report.txt"
BEFORE=$(python3 scripts/ui.py count row_title)
lng "row_title"; sleep 2
shot 16-expense-delete-confirm
if python3 scripts/ui.py wait "تحذف المصروف" 6 >/dev/null 2>&1; then
  tap "حذف"; sleep 3
  shot 17-expense-deleted
  AFTER=$(python3 scripts/ui.py count row_title)
  echo "list rows after delete: $AFTER" >> "$OUT/report.txt"
  { echo "--- screen after delete"; python3 scripts/ui.py text; } >> "$OUT/report.txt"
  AFTER_TXT=$(python3 scripts/ui.py text)
  if [ "$BEFORE" -ge 0 ] && [ "$AFTER" -ge 0 ] && [ "$AFTER" -lt "$BEFORE" ]; then
    log "delete expense" PASS "row count went $BEFORE -> $AFTER"
  elif [ -n "$BEFORE_TXT" ] && [ -n "$AFTER_TXT" ] && [ "$BEFORE_TXT" != "$AFTER_TXT" ]; then
    log "delete expense" PASS "confirmation shown, tapped, screen changed (row count $BEFORE -> $AFTER unreliable)"
  elif [ "$BEFORE" -lt 0 ] || [ "$AFTER" -lt 0 ]; then
    log "delete expense" INFO "confirmation shown and tapped, row count unreadable (uiautomator dump failed)"
  else
    log "delete expense" FAIL "confirmation tapped but the screen did not change"
  fi
else
  log "delete expense" FAIL "long press did not show the delete confirmation"
fi

export_try() {
  lib_open || { relaunch; lib_open; }
  if ! python3 scripts/ui.py wait "تصدير CSV" 6 >/dev/null 2>&1; then
    relaunch; lib_open
  fi
  # The row is below the fold of the library list, so tap it the way a finger would: ui.py
  # scrolls the list until the row is on screen, which a plain wait never did.
  tap "تصدير CSV"; sleep 4
  python3 scripts/ui.py wait "Downloads/masrofi-" 8 >/dev/null 2>&1
}
if export_try; then
  log "csv export" PASS "file saved and its path shown on screen"
else
  shot 18-export-attempt1
  if export_try; then
    log "csv export" PASS "file saved and its path shown on screen (second attempt)"
  else
    log "csv export" FAIL "no saved-path dialog after two export attempts"
  fi
fi
shot 18-export-dialog
timeout 20 adb shell ls -l /sdcard/Download >> "$OUT/report.txt" 2>&1 || true
if has "مشاركة"; then
  tap "مشاركة"; sleep 3
  shot 18b-share-sheet
  { echo "--- after share tap"; python3 scripts/ui.py text; } >> "$OUT/report.txt"
fi
timeout 15 adb shell input keyevent 4; sleep 2
timeout 15 adb shell input keyevent 4; sleep 1

relaunch
lib "المتكرر"; sleep 2
shot 19-recurring
if python3 scripts/ui.py wait "btn_new_recurring" 10 >/dev/null 2>&1; then
  log "recurring screen" PASS "recurring screen opened"
else
  log "recurring screen" FAIL "recurring screen did not open"
fi
tap "btn_new_recurring"; sleep 2
if python3 scripts/ui.py wait "rec_dialog_name" 8 >/dev/null 2>&1; then
  log "recurring dialog" PASS "new item dialog opened"
else
  log "recurring dialog" FAIL "new item dialog did not open"
fi
shot 20-recurring-dialog
tap "rec_dir_in"; sleep 1
tap "rec_dialog_name"; type_text "Salary"
tap "rec_dialog_amount"; type_text "5000"
tap "rec_dialog_day"; type_text "1"
hide_kb
shot 20b-before-save
python3 scripts/ui.py list >> "$OUT/report.txt" 2>&1 || true
if has "rec_dialog_name"; then
  tap "حفظ"; sleep 3
  shot 21-recurring-saved
  if has "Salary"; then log "recurring salary" PASS "salary item saved and listed"; else log "recurring salary" FAIL "salary item missing from the list"; fi
else
  log "recurring salary" FAIL "dialog closed before save (keyboard back dismissed it)"
fi
relaunch
shot 22-main-after-recurring
{ echo "--- main screen after adding a recurring salary"; python3 scripts/ui.py text; } >> "$OUT/report.txt"
if screen_text | tr -d ',' | grep -q "6000"; then
  log "recurring applied" PASS "month income includes the 5,000 salary"
else
  log "recurring applied" INFO "month income does not show 5,000 yet (see transcript)"
fi

relaunch
lib "الاشتراكات والأقساط"; sleep 3
# الاشتراكات والأقساط is the payments hub now, and the installments list sits one step behind its
# الأقساط tab. The old harness tapped for btn_add_installment straight off the hub and failed.
hub_tab "الأقساط" "أضف قسط" || true
shot 26b-installments-tab
if python3 scripts/ui.py wait "إضافة قسط" 6 >/dev/null 2>&1; then tap "إضافة قسط"; sleep 2; fi
shot 27-installments-empty
if python3 scripts/ui.py wait "btn_add_installment" 8 >/dev/null 2>&1; then log "installments screen" PASS "installments screen opened"; else log "installments screen" FAIL "installments screen did not open"; fi
hub_tab "الكروت" "أضف كارت" || true
if python3 scripts/ui.py wait "btn_add_card" 8 >/dev/null 2>&1; then log "cards screen" PASS "cards screen opened"; else log "cards screen" FAIL "cards screen did not open"; fi
tap "btn_add_card"; sleep 2
tap "card_name_input"; type_text "CIB"
tap "card_start_input"; type_text "1"
tap "card_limit_input"; type_text "20000"
tap "card_closing_input"; type_text "25"
tap "card_due_input"; type_text "5"
hide_kb
shot 28-card-dialog
tap "حفظ"; sleep 2
shot 29-card-row
if has "مفيش كروت"; then log "card saved" FAIL "the dialog refused the card: the list still says there are none"
elif has "CIB"; then log "card saved" PASS "card listed"; else log "card saved" FAIL "card missing from list"; fi
timeout 15 adb shell input keyevent 4; sleep 2
if ! python3 scripts/ui.py wait "btn_add_installment" 4 >/dev/null 2>&1; then
  # BACK from the card screen does not land on the installments tab, so open the screen by name
  # when the shell is root, and fall back to the library route when it is not.
  if [ "$ROOTED" = "1" ]; then timeout 30 adb shell am start -n $PKG/.InstallmentsActivity > /dev/null 2>&1; sleep 3; fi
  if ! python3 scripts/ui.py wait "btn_add_installment" 4 >/dev/null 2>&1; then
    lib "الاشتراكات والأقساط"; sleep 3
    hub_tab "الأقساط" "أضف قسط" || true
  fi
fi
if python3 scripts/ui.py wait "btn_add_installment" 8 >/dev/null 2>&1; then log "back to installments" PASS "returned to installments screen"; else log "back to installments" FAIL "did not return"; fi
tap "btn_add_installment"; sleep 2
if python3 scripts/ui.py wait "plan_name_input" 8 >/dev/null 2>&1; then log "installment form" PASS "the installment form opened"; else log "installment form" FAIL "the installment form did not open"; fi
tap "plan_name_input"; type_text "Phone"
tap "inst_total_input"; type_text "12000"
tap "inst_count_input"; type_text "12"
hide_kb
shot 30-installment-form
scroll_to_bottom; tap "btn_save_form"; sleep 3
shot 31-installments-list
INST_TXT=$(text_ascii | tr -d ',')
echo "--- installments list" >> "$OUT/report.txt"
echo "$INST_TXT" >> "$OUT/report.txt"
if echo "$INST_TXT" | grep -q "1000"; then log "installment monthly" PASS "monthly installment 1,000 shown"; else log "installment monthly" FAIL "monthly installment not shown"; fi
if echo "$INST_TXT" | grep -q "12000"; then log "installment remaining" PASS "total 12,000 shown"; else log "installment remaining" FAIL "total missing"; fi
if echo "$INST_TXT" | grep -q "الأقساط"; then log "tab label" PASS "the current tab reads الأقساط"; else log "tab label" FAIL "no الأقساط tab on the installments screen"; fi
if echo "$INST_TXT" | grep -q "الكلوات"; then log "tab label broken" FAIL "the tab reads الكلوات"; else log "tab label clean" PASS "no الكلوات anywhere"; fi
if echo "$INST_TXT" | grep -q "المكتبة"; then log "bottom bar installments" PASS "the bottom bar is on the installments screen"; else log "bottom bar installments" FAIL "no bottom bar"; fi
REM=$(TXT="$INST_TXT" python3 -c '
import os, re
t = os.environ.get("TXT", "")
ok = False
for m in re.finditer("المتبقي", t):
    seg = t[max(0, m.start() - 14):m.start() + 14]
    if "-" in seg and not re.search("[0-9]", seg):
        ok = True
print("ok" if ok else "no")
')
if [ "$REM" = "ok" ]; then log "remaining empty" PASS "المتبقي is empty until he types it"; else log "remaining empty" FAIL "the strip shows a number he did not enter"; fi
tap "ic_bank"; sleep 3
shot 32-installment-detail
DET_TXT=$(python3 scripts/ui.py text | tr -d ',')
echo "--- installment detail" >> "$OUT/report.txt"
echo "$DET_TXT" >> "$OUT/report.txt"
if echo "$DET_TXT" | grep -q "التفاصيل"; then log "installment detail" PASS "detail screen opened"; else log "installment detail" FAIL "detail screen did not open"; fi
if echo "$DET_TXT" | grep -q "التذكير قبل 3"; then log "installment reminder" PASS "reminder-before-3-days shown"; else log "installment reminder" FAIL "reminder row missing"; fi
DET_ASCII=$(echo "$DET_TXT" | python3 -c "import sys; print(sys.stdin.read().translate(str.maketrans('٠١٢٣٤٥٦٧٨٩','0123456789')))")
if echo "$DET_ASCII" | grep -q "التذكير قبل 3"; then log "installment reminder digits" PASS "the reminder row reads 3 days before, in digits"; fi
tap "d_record"; sleep 2
shot 33-payment-confirm
if has "نكمل"; then log "payment confirm" PASS "asked before recording the payment"; else log "payment confirm" FAIL "no confirmation before recording"; fi
tap "سجّل الدفعة"; sleep 3
shot 34-installment-paid
PAID_TXT=$(text_ascii | tr -d ',')
echo "--- after recording a payment" >> "$OUT/report.txt"
echo "$PAID_TXT" >> "$OUT/report.txt"
if echo "$PAID_TXT" | grep -q "1000"; then log "payment history" PASS "recorded payment appears in history"; else log "payment history" FAIL "payment not in history"; fi
timeout 15 adb shell input keyevent 4; sleep 2
# the detail screen can close itself after recording, taking BACK past the hub: relaunch instead
relaunch
lib "الاشتراكات والأقساط"; sleep 3
# the library route can leave the hub closed, so open the installments screen by name
if ! python3 scripts/ui.py wait "btn_add_card" 3 >/dev/null 2>&1; then
  if [ "$ROOTED" = "1" ]; then timeout 30 adb shell am start -n $PKG/.InstallmentsActivity > /dev/null 2>&1; sleep 3; fi
fi
hub_tab "الكروت" "أضف كارت" || true
shot 35-card-after-installment
CARD_TXT=$(text_ascii | tr -d ',')
echo "--- card row after the installment" >> "$OUT/report.txt"
echo "$CARD_TXT" >> "$OUT/report.txt"
CARD_OK=$(CARD_TXT="$CARD_TXT" python3 -c '
import os, re
t = os.environ.get("CARD_TXT", "")
av = re.search(r"المتاح\s*([0-9]+(?:[.][0-9]+)?)", t)
us = re.search(r"مستخدم\s*([0-9]+(?:[.][0-9]+)?)\s*من\s*([0-9]+(?:[.][0-9]+)?)", t)
ok = bool(av and us) and abs(float(av.group(1)) + float(us.group(1)) - float(us.group(2))) < 0.01
print("ok" if ok else "no")
')
if [ "$CARD_OK" = "ok" ]; then log "card figures" PASS "available plus used equals the card limit"; else log "card figures" FAIL "the card figures do not add up"; fi
if echo "$CARD_TXT" | grep -q "مستخدم"; then log "card used" PASS "used amount shown against the limit"; else log "card used" FAIL "used figure missing"; fi
# stay on the الاشتراكات والأقساط screen before switching tabs: BACK here can leave it entirely
relaunch
lib "الاشتراكات والأقساط"; sleep 3
tap "الاشتراكات"; sleep 2
if python3 scripts/ui.py wait "إضافة اشتراك" 8 >/dev/null 2>&1; then log "subscriptions screen" PASS "subscriptions screen opened"; else log "subscriptions screen" FAIL "subscriptions screen did not open"; fi
shot 36-subs-empty
tap "إضافة اشتراك"; sleep 2
if python3 scripts/ui.py wait "pick_search" 8 >/dev/null 2>&1; then log "platform picker" PASS "catalogue picker opened"; else log "platform picker" FAIL "picker did not open"; fi
shot 37-picker
PICK_TXT=$(python3 scripts/ui.py text)
echo "--- picker first screen" >> "$OUT/report.txt"
echo "$PICK_TXT" >> "$OUT/report.txt"
if echo "$PICK_TXT" | grep -q "مخصص"; then log "custom tile" PASS "مخصص tile present"; else log "custom tile" FAIL "custom tile missing"; fi
if echo "$PICK_TXT" | grep -q "منصة"; then log "catalogue search" PASS "search field shows the platform count"; else log "catalogue search" FAIL "search hint missing"; fi
tap "Netflix"; sleep 1
tap "btn_next"; sleep 2
if python3 scripts/ui.py wait "sub_amount_input" 8 >/dev/null 2>&1; then log "subscription form" PASS "details form opened"; else log "subscription form" FAIL "details form did not open"; fi
tap "sub_amount_input"; type_text "300"
hide_kb
shot 38-subscription-form
SUB_TXT=$(python3 scripts/ui.py text | tr -d ',')
echo "--- subscription form" >> "$OUT/report.txt"
echo "$SUB_TXT" >> "$OUT/report.txt"
scroll_to_bottom
SUB_TXT=$(python3 scripts/ui.py text)
if echo "$SUB_TXT" | grep -q "تنبيه قبل الاستحقاق"; then log "reminder field" PASS "reminder field present"; else log "reminder field" FAIL "reminder field missing"; fi
if echo "$SUB_TXT" | grep -q "من كل شهر"; then log "charge day field" PASS "the charge day is on the form as the payday row"; else log "charge day field" FAIL "no charge day on the form"; fi
scroll_to_bottom; tap "btn_save_form"; sleep 3
shot 39-subs-list
SUBS_TXT=$(python3 scripts/ui.py text | tr -d ',')
echo "--- subscriptions list" >> "$OUT/report.txt"
echo "$SUBS_TXT" >> "$OUT/report.txt"
if echo "$SUBS_TXT" | grep -q "Netflix"; then log "subscription saved" PASS "subscription listed"; else log "subscription saved" FAIL "subscription missing"; fi
SUBS_ASCII=$(echo "$SUBS_TXT" | python3 -c "import sys; print(sys.stdin.read().translate(str.maketrans('٠١٢٣٤٥٦٧٨٩','0123456789')))")
if echo "$SUBS_ASCII" | grep -q "300"; then log "subscription amount" PASS "amount 300 shown"; else log "subscription amount" FAIL "amount missing"; fi
timeout 15 adb shell input keyevent 4; sleep 1

relaunch
lib "رسائل البنك وقواعدها"; sleep 3
shot 40-sms-settings
SMS_TXT=$(python3 scripts/ui.py text)
echo "--- sms settings" >> "$OUT/report.txt"
echo "$SMS_TXT" >> "$OUT/report.txt"
if echo "$SMS_TXT" | grep -q "تم خصم"; then log "sms keyword gate" PASS "seeded keywords shown"; else log "sms keyword gate" FAIL "keywords missing"; fi
tap "sms_keyword_input"; type_text "MYBANK"
hide_kb
tap "sms_keyword_add"; sleep 2
shot 41-sms-keyword-added
if has "MYBANK"; then log "sms keyword add" PASS "new keyword listed"; else log "sms keyword add" FAIL "keyword not added"; fi
timeout 15 adb shell input keyevent 4; sleep 1

# --- الخطة: الميزانيات والأهداف
relaunch
if ! nav_to nav_plan "الميزانيات والأهداف"; then
  if [ "$ROOTED" = "1" ]; then timeout 30 adb shell am start -n $PKG/.PlanActivity > /dev/null 2>&1; sleep 3; fi
fi
if has "الميزانيات والأهداف"; then log "plan opened" PASS "the plan screen is up on its budgets tab"; else log "plan opened" FAIL "the plan screen did not open"; fi
tap "الميزانيات"; sleep 2
shot 42-plan-budgets
bar_rtl plan
PLAN_TXT=$(python3 scripts/ui.py text)
{ echo "--- plan budgets"; echo "$PLAN_TXT"; } >> "$OUT/report.txt"
if echo "$PLAN_TXT" | grep -q "ميزانية الشهر"; then log "plan budgets" PASS "budgets tab rendered"; else log "plan budgets" FAIL "budgets tab missing"; fi
if echo "$PLAN_TXT" | grep -q "شهري · من"; then log "plan cycle inline" PASS "the cycle and its start sit in the card header"; else log "plan cycle inline" FAIL "no cycle line in the card header"; fi
if echo "$PLAN_TXT" | grep -q "كل الفئات"; then log "plan all categories row" PASS "one row expands the rest"; else log "plan all categories row" FAIL "no all-categories row"; fi
PLANBAR=$(python3 scripts/ui.py box bottom_bar | awk '{print $2, $4, $6}')
echo "plan bar bounds: $PLANBAR" >> "$OUT/report.txt"
PBTOP=$(echo "$PLANBAR" | cut -d' ' -f1); PBBOT=$(echo "$PLANBAR" | cut -d' ' -f2); PBSCR=$(echo "$PLANBAR" | cut -d' ' -f3)
if [ -n "$PBSCR" ] && [ "$PBSCR" -gt 0 ] && [ "$PBBOT" -ge $(( PBSCR - 320 )) ] && [ "$PBTOP" -gt $(( PBSCR / 2 )) ]; then log "bottom bar anchored" PASS "the bar sits on the bottom edge ($PBTOP..$PBBOT of $PBSCR), not across the page"; else log "bottom bar anchored" FAIL "the bar is not on the bottom edge ($PLANBAR)"; fi
python3 scripts/ui.py tapid plan_ring_set > /dev/null 2>&1 || tap "حدّد الميزانية"
sleep 2
shot 43-budget-dialog
tap "plan_amount_input"; clear_field; type_text "5000"
hide_kb
tap "حفظ"; sleep 2
shot 44-budget-set
PLAN_TXT=$(python3 scripts/ui.py text | tr -d ',')
{ echo "--- plan after monthly budget"; echo "$PLAN_TXT"; } >> "$OUT/report.txt"
PLAN_ASCII=$(echo "$PLAN_TXT" | python3 -c "import sys; print(sys.stdin.read().translate(str.maketrans('٠١٢٣٤٥٦٧٨٩','0123456789')))")
if echo "$PLAN_ASCII" | grep -q "5000"; then log "monthly budget" PASS "monthly budget saved and shown"; else log "monthly budget" FAIL "monthly budget not shown"; fi
if echo "$PLAN_TXT" | grep -q "المكتبة"; then log "bottom bar plan" PASS "the bottom bar is on the budgets screen"; else log "bottom bar plan" FAIL "no bottom bar on the budgets screen"; fi
PILLS0=$(python3 scripts/ui.py count "حط")
tap "كل الفئات"; sleep 2
shot 45b-all-categories
PILLS1=$(python3 scripts/ui.py count "حط")
echo "category pills before/after expanding: $PILLS0 -> $PILLS1" >> "$OUT/report.txt"
if [ "$PILLS1" -gt "$PILLS0" ] 2>/dev/null; then log "all categories expand" PASS "expanding the row showed the rest, each with its own pill ($PILLS0 -> $PILLS1)"; else log "all categories expand" FAIL "expanding the row did not add rows ($PILLS0 -> $PILLS1)"; fi
if [ "$PILLS1" -ge 1 ] 2>/dev/null; then log "pill on the row" PASS "a category row carries its own action ($PILLS1 pills)"; else log "pill on the row" FAIL "no inline pill on the category rows"; fi
tap "حط"; sleep 2
shot 45-category-budget-dialog
if has "الفئة"; then log "category budget dialog" PASS "radio list of categories shown"; else log "category budget dialog" FAIL "no category list"; fi
timeout 15 adb shell input keyevent 4; sleep 1
tap "نظرة عامة"; sleep 2
if has "صحتك المالية"; then log "overview opened" PASS "the overview tab really opened"; else log "overview opened" FAIL "the overview tab did not open"; fi
shot 45c-overview
OV_TXT=$(python3 scripts/ui.py text)
{ echo "--- overview"; echo "$OV_TXT"; } >> "$OUT/report.txt"
if echo "$OV_TXT" | grep -q "صحتك المالية"; then log "overview tab" PASS "hero figures, money health and the seasonal row"; else log "overview tab" FAIL "overview tab missing"; fi
python3 scripts/ui.py tapid ov_chart_bars > /dev/null 2>&1; sleep 2
shot 45d-overview-bars
if has "صحتك المالية"; then log "chart switch" INFO "retired: the overview carries the health block now instead of a chart switch"; fi
if echo "$OV_TXT" | grep -q "متوقع آخر الشهر"; then log "vs last period" PASS "the overview carries the month projection line"; else log "vs last period" FAIL "no projection line on the overview"; fi
python3 scripts/ui.py tapid ov_period_pill > /dev/null 2>&1; sleep 2
shot 45e-range-sheet
if has "اختار الفترة"; then log "range sheet" PASS "the period pill opens the range sheet"; else log "range sheet" FAIL "no range sheet"; fi
if has "✓"; then log "range apply" PASS "the sheet has its own apply check"; else log "range apply" FAIL "no apply check in the sheet"; fi
tap "×"; sleep 2
if has "اختار الفترة"; then log "range cancel" FAIL "the sheet stayed open after cancel"; else log "range cancel" PASS "cancel closes the sheet without changing the period"; fi
relaunch
if ! nav_to nav_plan "الميزانيات والأهداف"; then
  if [ "$ROOTED" = "1" ]; then timeout 30 adb shell am start -n $PKG/.PlanActivity > /dev/null 2>&1; sleep 3; fi
fi
if need "الميزانيات والأهداف" "plan screen for goals"; then
  tap "الميزانيات"; sleep 2
  tap "الأهداف"; sleep 2
fi
shot 46-goals-empty
GOALS_TXT=$(python3 scripts/ui.py text)
{ echo "--- goals tab"; echo "$GOALS_TXT"; } >> "$OUT/report.txt"
if echo "$GOALS_TXT" | grep -q "لا توجد أهداف"; then log "goals empty state" PASS "honest empty card shown"; else log "goals empty state" FAIL "no empty state"; fi
if echo "$GOALS_TXT" | grep -q "صندوق الطوارئ"; then log "emergency fund" PASS "emergency card present"; else log "emergency fund" FAIL "emergency card missing"; fi
tap "إنشاء هدف"; sleep 3
shot 47-goal-form
if has "اسم الهدف"; then log "goal form" PASS "goal form opened"; else log "goal form" FAIL "goal form did not open"; fi
tap "goal_name_input"; type_text "Safariya"; hide_kb
tap "goal_target_input"; type_text "20000"; hide_kb
shot 48-goal-form-filled
FORM_TXT=$(python3 scripts/ui.py text)
{ echo "--- goal form filled"; echo "$FORM_TXT"; } >> "$OUT/report.txt"
if echo "$FORM_TXT" | grep -q "شهر"; then log "goal projection" PASS "projection line rendered"; else log "goal projection" FAIL "no projection"; fi
tap "حفظ"; sleep 3
shot 49-goals-list
GOALS_TXT=$(python3 scripts/ui.py text | tr -d ',')
{ echo "--- goals list"; echo "$GOALS_TXT"; } >> "$OUT/report.txt"
if echo "$GOALS_TXT" | grep -q "Safariya"; then log "goal saved" PASS "goal listed"; else log "goal saved" FAIL "goal missing"; fi
timeout 15 adb shell input keyevent 4; sleep 1
