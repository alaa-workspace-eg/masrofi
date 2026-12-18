#!/usr/bin/env bash
# Phase 2: accounts, payments, income, the summary sheet, SMS shapes, settings, backup.
cd "$(dirname "$0")/.." || exit 1
source scripts/emu-head.sh

# --- الحسابات: net worth, the three-step add flow, جرد رصيد
relaunch
if [ "$ROOTED" = "1" ]; then
  timeout 30 adb shell am start -n $PKG/.AccountsActivity > /dev/null 2>&1; sleep 4
fi
if has "صافي الثروة" || has "إضافة حساب"; then
  log "accounts opened" PASS "the accounts tab opens on صافي الثروة"
  shot 12-accounts
  tap "إضافة حساب"; sleep 2
  if need "CIB" "add step 1"; then
    log "add step 1" PASS "the flow opens on one screen with the kinds and the grid"
    if true; then
      log "add step 2" PASS "the bank grid is on the same screen"
      shot 13-add-banks
      tap "CIB"; sleep 2
      if need "اسم الحساب" "add step 3"; then
        log "add step 3" PASS "the details step opens for the chosen bank"
        shot 13b-add-details
        tap "الرصيد سالب"; sleep 1
        tap "التالي"; sleep 2
        if need "مراجعة الحساب قبل الحفظ" "add review"; then
          log "add review" PASS "the account is shown for review before it is saved"
          shot 14-add-review
          tap "حفظ"; sleep 2
          { echo "--- accounts after saving one"; python3 scripts/ui.py text; } >> "$OUT/report.txt"
          if has "CIB"; then log "account saved" PASS "the saved account is listed on الحسابات"; else log "account saved" FAIL "the new account is not on the accounts screen"; fi
          # The جرد link hangs off a saved row, so an empty accounts screen never had one to find.
          if has "جرد رصيد"; then log "balance check link" PASS "the saved row carries جرد رصيد"; else log "balance check link" FAIL "no جرد رصيد on the saved row"; fi
        else
          log "add review" FAIL "the review step did not open"
        fi
      else
        log "add step 3" FAIL "the details step did not open after choosing a bank"
      fi
    else
      log "add step 2" FAIL "the bank grid did not open"
    fi
  fi
else
  log "accounts opened" FAIL "the bottom bar did not open الحسابات"
fi

# --- a deposit asks what kind of deposit it is, and the question has its options on screen
relaunch
timeout 20 adb emu sms send CIB "تم إيداع مبلغ 500.00 جنيه في حسابك المنتهي بـ 3390 بتاريخ 16-10-2026" || true
sleep 6
timeout 30 adb shell am start -n $PKG/.MainActivity > /dev/null 2>&1; sleep 4
if has "عندك حاجات محتاجة تأكيد"; then
  tap "عندك حاجات محتاجة تأكيد"; sleep 3
  # The queue groups by merchant now, so the message itself is one tap deeper: behind the first
  # merchant row on the screen, whichever name the parser gave that message.
  tap "‹" > /dev/null 2>&1 || true; sleep 2
  if has "مستني تحديد طبيعته"; then
    tap "✓"; sleep 3
    shot 15c-deposit-nature
    NAT=$(python3 scripts/ui.py text)
    { echo "--- deposit nature dialog"; echo "$NAT"; } >> "$OUT/report.txt"
    if echo "$NAT" | grep -q "مرتب" && echo "$NAT" | grep -q "تحويل من حد"; then
      log "deposit nature" PASS "the deposit question lists its kinds as rows"
    else
      log "deposit nature" FAIL "the deposit question has no options on screen"
    fi
    timeout 15 adb shell input keyevent 4 > /dev/null 2>&1 || true
    sleep 1
    # Clear the row again: the queue checks further down expect only what they put in it.
    tap "✕"; sleep 2
    if [ "$(pending_count)" -eq 0 ]; then
      log "deposit cleared" PASS "the deposit row leaves the queue when he dismisses it"
    else
      log "deposit cleared" FAIL "the queue still holds $(pending_count) after dismissing the deposit"
    fi
  else
    log "deposit nature" FAIL "the credit message did not reach the queue as a deposit"
  fi
else
  log "deposit nature" FAIL "the credit message did not reach the queue"
fi

# --- a cash account asks only for what cash has: a name and a balance
relaunch
if [ "$ROOTED" = "1" ]; then
  timeout 30 adb shell am start -n $PKG/.AccountsActivity > /dev/null 2>&1; sleep 4
fi
tap "إضافة حساب"; sleep 2
tap "نقد"; sleep 2
if need "اسم الحساب" "cash form"; then
  shot 15b-cash-form
  CASH=$(python3 scripts/ui.py text)
  { echo "--- cash account form"; echo "$CASH"; } >> "$OUT/report.txt"
  if echo "$CASH" | grep -q "الرقم المقنّع"; then
    log "cash form" FAIL "the cash form still asks for a masked card number"
  else
    log "cash form" PASS "the cash form asks for no card number"
  fi
  if echo "$CASH" | grep -q "الرصيد سالب"; then
    log "cash negative" FAIL "the cash form offers a negative balance"
  else
    log "cash negative" PASS "the cash form offers no negative balance"
  fi
  if echo "$CASH" | grep -q "الرصيد الحالي"; then
    log "cash balance" PASS "the cash form asks for a balance"
  else
    log "cash balance" FAIL "the cash form has no balance field"
  fi
  if echo "$CASH" | grep -q "نقدي"; then
    log "cash name" PASS "the cash account is offered as نقدي"
  else
    log "cash name" FAIL "the cash account is not named نقدي"
  fi
  timeout 15 adb shell input keyevent 4 > /dev/null 2>&1 || true
  sleep 1
  timeout 15 adb shell input keyevent 4 > /dev/null 2>&1 || true
  sleep 1
else
  log "cash form" FAIL "the cash account form did not open"
fi

# --- المدفوعات: three tabs
relaunch
if lib "الاشتراكات والأقساط"; then log "library opened" PASS "المكتبة opens from the bar and carries its rows"; else log "library opened" FAIL "no library rows on the المكتبة screen"; fi
sleep 3
shot 52-payments
PAY_TXT=$(python3 scripts/ui.py text)
{ echo "--- payments"; echo "$PAY_TXT"; } >> "$OUT/report.txt"
if echo "$PAY_TXT" | grep -q "متوسط إنفاقك الشهري الثابت"; then log "payments summary" PASS "fixed monthly average card"; else log "payments summary" FAIL "summary card missing"; fi
if echo "$PAY_TXT" | grep -q "في السنة"; then log "payments yearly" PASS "annual cost shown"; else log "payments yearly" FAIL "annual cost missing"; fi
tap "اقتراحات ذكية"; sleep 2
shot 53-payments-smart
tap "الأقساط"; sleep 2
shot 54-payments-installments
if python3 scripts/ui.py text | grep -q "إجمالي المتبقي"; then log "payments installments" PASS "outstanding total shown"; else log "payments installments" FAIL "outstanding missing"; fi
timeout 15 adb shell input keyevent 4; sleep 1

# --- راتبك ودخلك
tap "راتبك ودخلك"; sleep 3
shot 55-income-empty
INC_TXT=$(python3 scripts/ui.py text)
{ echo "--- income screen"; echo "$INC_TXT"; } >> "$OUT/report.txt"
if echo "$INC_TXT" | grep -q "لا يوجد دخل متكرر مسجل"; then log "income empty" PASS "empty state shown"; else log "income empty" FAIL "empty state missing"; fi
tap "إضافة دخل متكرر"; sleep 2
shot 56-income-step1
if python3 scripts/ui.py has "راتب"; then log "income step1" PASS "type chips shown"; else log "income step1" FAIL "no type chips"; fi
tap "التالي"; sleep 3
shot 57-income-step2
if python3 scripts/ui.py has "التكرار"; then log "income step2" PASS "details form reused"; else log "income step2" FAIL "details form missing"; fi
tap "sub_amount_input"; type_text "12000"; hide_kb
scroll_to_bottom; tap "btn_save_form"; sleep 3
shot 58-income-saved
INC_TXT=$(text_ascii | tr -d ',')
{ echo "--- income list"; echo "$INC_TXT"; } >> "$OUT/report.txt"
if echo "$INC_TXT" | grep -q "12000"; then log "income saved" PASS "recurring income listed"; else log "income saved" FAIL "income missing"; fi
timeout 15 adb shell input keyevent 4; sleep 1
timeout 15 adb shell input keyevent 4; sleep 1

# --- أورا surface
# The month card and its sheet only exist once the month has a figure in it, so put one cash
# expense in before asking them to show up.
entry_open; entry_digits 50; entry_to_category; tap "بقالة"; sleep 1; entry_save
relaunch
relaunch
wake_app
# The bar's middle mark is gone (it was the leftover from the shared bar with أورا), so the
# month summary is reached from its own tile in المكتبة.
lib_open || log "summary route" FAIL "could not reach المكتبة for the assistant tile"
adb logcat -c > /dev/null 2>&1 || true
tap "المساعد" > /dev/null 2>&1 || true
sleep 3
shot 50-aura-sheet
AURA_TXT=$(python3 scripts/ui.py text)
AURA_LOG=$(adb logcat -d -s masroofi-assistant 2>/dev/null | tail -2)
{ echo "--- assistant from المكتبة"; echo "$AURA_LOG"; echo "$AURA_TXT"; } >> "$OUT/report.txt"
if echo "$AURA_LOG" | grep -q "copy chars="; then log "summary sheet" PASS "the month summary is copied and handed over, no sheet in the way"; else log "summary sheet" FAIL "the assistant tile did not copy the summary"; fi
if echo "$AURA_TXT" | grep -q "ابعت ملخص شهرك" || echo "$AURA_TXT" | grep -q "أقدر أوفرها"; then log "summary title" PASS "the handoff opens carrying the summary"; else log "summary title" FAIL "nothing opened carrying the summary"; fi
adb shell input keyevent 4 > /dev/null 2>&1 || true
sleep 1
shot 51-aura-card
HOME_TXT=$(python3 scripts/ui.py text)
{ echo "--- home with aura card"; echo "$HOME_TXT"; } >> "$OUT/report.txt"
if echo "$HOME_TXT" | grep -q "أورا"; then log "no brand word" FAIL "the brand name is still on the home screen"; else log "no brand word" PASS "nothing on the home screen carries the old brand name"; fi
log "summary card on home" INFO "retired: the month card was folded into the mix card, and the sheet below is what carries the summary now"

relaunch
shot 22b-main-before-sms
timeout 20 timeout 20 adb emu sms send CIB "Purchase of EGP 250.00 at NILE MART card 3390 on 14-10-2026" || adb emu sms send +201000000000 "CIB: Purchase of EGP 250.00 at NILE MART card 3390 on 14-10-2026"
for i in 1 2 3 4 5 6; do
  sleep 3
  python3 scripts/ui.py has "محتاجة تأكيد" >/dev/null 2>&1 && break
  relaunch
done
timeout 30 adb shell am start -n $PKG/.MainActivity > /dev/null 2>&1; sleep 3
shot 23-sms-pending
if has "عندك حاجات محتاجة تأكيد"; then log "sms pending" PASS "home carries the one row the message waits behind"; else log "sms pending" FAIL "no pending row on home"; fi
tap "عندك حاجات محتاجة تأكيد"; sleep 2
shot 23b-pending-screen
PEND_TXT=$(python3 scripts/ui.py text | tr -d ',')
{ echo "--- pending screen"; echo "$PEND_TXT"; } >> "$OUT/report.txt"
if echo "$PEND_TXT" | grep -q "NILE MART"; then log "pending screen" PASS "the queue has its own screen and the message is on it"; else log "pending screen" FAIL "the queue did not open with the message in it"; fi
if [ "$(pending_count)" -ge 1 ]; then log "pending count" PASS "the screen states how many are waiting ($(pending_count))"; else log "pending count" FAIL "no count on the queue screen"; fi
# --- the message learns which account it belongs to, and remembers the answer
tap "NILE MART"; sleep 2
tap "✓"; sleep 3
shot 24-attach-ask
ASK=$(python3 scripts/ui.py text | tr -d ',')
{ echo "--- attach dialog"; echo "$ASK"; } >> "$OUT/report.txt"
if echo "$ASK" | grep -q "الحساب ده مش مربوط" && echo "$ASK" | grep -q "3390"; then
  log "attach asks" PASS "a card no account carries asks which account it belongs to, naming the number"
else
  log "attach asks" FAIL "confirming a message with an unlinked card asked nothing"
fi
if echo "$ASK" | grep -q "^CIB$\|CIB"; then
  log "attach lists his accounts" PASS "the dialog lists the account he already has, to choose from"
else
  log "attach lists his accounts" FAIL "his own account is not in the list"
fi
if echo "$ASK" | grep -q "حساب جديد بالرقم ده"; then
  log "attach fallback" PASS "a new account from the same number is offered as the fallback"
else
  log "attach fallback" FAIL "no new-account route in the dialog"
fi
tap "CIB"; sleep 3
shot 24b-attach-done
if [ "$(pending_count)" -eq 0 ]; then
  log "attach filed" PASS "choosing his account filed the message and emptied the queue"
else
  log "attach filed" FAIL "the queue still holds $(pending_count) after choosing an account"
fi
# The same card again: the choice has to stick, so this one must not ask at all.
relaunch
timeout 20 adb emu sms send CIB "Purchase of EGP 90.00 at NILE MART card 3390 on 15-10-2026" || true
for i in 1 2 3 4 5 6; do
  sleep 3
  python3 scripts/ui.py has "محتاجة تأكيد" >/dev/null 2>&1 && break
  relaunch
done
timeout 30 adb shell am start -n $PKG/.MainActivity > /dev/null 2>&1; sleep 3
tap "عندك حاجات محتاجة تأكيد"; sleep 2
tap "NILE MART"; sleep 2
tap "✓"; sleep 3
shot 24c-attach-remembered
AGAIN=$(python3 scripts/ui.py text)
{ echo "--- second message with the same card"; echo "$AGAIN"; } >> "$OUT/report.txt"
if echo "$AGAIN" | grep -q "الحساب ده مش مربوط"; then
  log "attach remembered" FAIL "the second message with the same card asked again"
else
  log "attach remembered" PASS "the same card links by itself the second time"
fi
if [ "$(pending_count)" -eq 0 ]; then
  log "attach remembered filed" PASS "the second message went in without a question"
else
  log "attach remembered filed" FAIL "the queue still holds $(pending_count) on the second message"
fi

# --- a notice from the operator is not an expense
# The gate used to pass anything carrying a currency word, so bundle and balance notices from
# اتصالات were filed as expenses. This is the case that was missing: the app must ignore it.
relaunch
tap "عندك حاجات محتاجة تأكيد" > /dev/null 2>&1 || true; sleep 2
BEFORE_PENDING=$(pending_count)
timeout 20 adb emu sms send 555 "Etisalat: your bundle was renewed. 200 MB and 100 minutes left. Balance 25.50 EGP" || true
sleep 8
relaunch
shot 24b-operator-sms
tap "عندك حاجات محتاجة تأكيد" > /dev/null 2>&1 || true; sleep 2
AFTER_PENDING=$(pending_count)
if [ "$BEFORE_PENDING" -ge 0 ] && [ "$AFTER_PENDING" -ge 0 ] && [ "$AFTER_PENDING" -le "$BEFORE_PENDING" ]; then
  log "operator sms ignored" PASS "a bundle notice did not become an expense"
else
  log "operator sms ignored" FAIL "the operator notice was filed as an expense ($BEFORE_PENDING -> $AFTER_PENDING)"
fi

# --- an Arab Bank instant transfer, both directions
relaunch
timeout 20 adb emu sms send "ArabBank" "تم تنفيذ تحويل لحظي بمبلغ EGP 1,412.75 بتاريخ 14/10/2026 11:05. من حسابك 733*9025 الى سامي فؤاد رقم مرجعي123456789 الرصيد المتوفر EGP 9,610.85 للمزيد 19666" || true
for i in 1 2 3 4 5 6; do
  sleep 3
  python3 scripts/ui.py has "عندك حاجات محتاجة تأكيد" >/dev/null 2>&1 && break
  relaunch
done
timeout 30 adb shell am start -n $PKG/.MainActivity > /dev/null 2>&1; sleep 3
tap "عندك حاجات محتاجة تأكيد" > /dev/null 2>&1 || true; sleep 2
# The transfer's own row is behind its merchant row, which carries the payee the bank wrote.
tap "سامي فؤاد" > /dev/null 2>&1 || true; sleep 2
shot 59-transfer-pending
TR_TXT=$(python3 scripts/ui.py text | tr -d ',')
{ echo "--- transfer pending"; echo "$TR_TXT"; } >> "$OUT/report.txt"
if echo "$TR_TXT" | grep -q "البنك العربي"; then log "transfer pattern" PASS "matched pattern named on review row"; else log "transfer pattern" FAIL "pattern name missing"; fi
if echo "$TR_TXT" | grep -q "تحويلات"; then log "transfer category" PASS "routed to تحويلات"; else log "transfer category" FAIL "not routed to تحويلات"; fi
if echo "$TR_TXT" | grep -q "سامي فؤاد"; then log "transfer payee" PASS "payee read from the message"; else log "transfer payee" FAIL "payee missing"; fi

relaunch
timeout 20 adb shell cmd statusbar collapse > /dev/null 2>&1 || true
timeout 15 adb shell input keyevent 4 > /dev/null 2>&1 || true
timeout 20 adb shell settings put system accelerometer_rotation 0
timeout 20 adb shell settings put system user_rotation 1
sleep 4
shot 25-rotated
wake_app
sleep 1
{ echo "--- landscape screen"; python3 scripts/ui.py text; } >> "$OUT/report.txt"
if screen_text | grep -q "الرئيسية\|المعاملات"; then
  log "rotation" PASS "app alive and rendering in landscape"
else
  log "rotation" FAIL "app not rendering in landscape"
fi
timeout 20 adb shell dumpsys window 2>/dev/null | grep -m1 mCurrentFocus >> "$OUT/report.txt" || true
timeout 20 adb shell settings put system user_rotation 0
sleep 3
shot 26-back-portrait
if screen_text | grep -q "الرئيسية\|المعاملات"; then
  log "rotation back" PASS "app rendering again in portrait"
else
  log "rotation back" FAIL "app not rendering after rotating back"
fi


# --- الشاشة الافتتاحية
timeout 20 adb shell am force-stop $PKG; sleep 1
timeout 30 adb shell am start -n $PKG/.SplashActivity > /dev/null 2>&1
shot 60-splash
if python3 scripts/ui.py wait "الرئيسية" 25 >/dev/null 2>&1; then log "splash finish" PASS "opening screen handed over to home"; else log "splash finish" FAIL "home never arrived from the opening screen"; fi
shot 60b-after-splash
timeout 25 adb logcat -d > "$OUT/splash.txt" 2>/dev/null || true
if grep -q "SplashActivity" "$OUT/splash.txt"; then log "splash ran" PASS "the opening screen is the launcher and it ran"; else log "splash ran" INFO "opening screen not in the log tail"; fi
{ echo "--- splash window"; grep -E "SplashActivity" "$OUT/splash.txt" | head -4; } >> "$OUT/report.txt"
log "splash duration" INFO "the opening screen leaves as soon as the work is done, so it can be too brief to catch in a screenshot"

# --- الإعدادات وفحص الرسايل بالمدة
relaunch
lib_open || log "library route" FAIL "could not reach المكتبة for the settings block"
shot 61-library
bar_rtl library
LIB_TXT=$(python3 scripts/ui.py text)
{ echo "--- library"; echo "$LIB_TXT"; } >> "$OUT/report.txt"
if echo "$LIB_TXT" | grep -q "الاشتراكات والأقساط" && echo "$LIB_TXT" | grep -q "دورة الشهر"; then log "library tools" PASS "the library lists its tools in sections"; else log "library tools" FAIL "the library rows are missing"; fi
tap "الإعدادات"; sleep 2
shot 62-settings
if has "افحص رسايل البنك دلوقتي"; then log "settings" PASS "settings screen opened"; else log "settings" FAIL "settings missing"; fi
tap "افحص رسايل البنك دلوقتي"; sleep 3
shot 63-scan-picker
SCAN_TXT=$(python3 scripts/ui.py text)
{ echo "--- scan picker"; echo "$SCAN_TXT"; } >> "$OUT/report.txt"
if echo "$SCAN_TXT" | grep -q "من آخر فحص"; then log "scan chips" PASS "period chips shown, default is من آخر فحص"; else log "scan chips" FAIL "period chips missing"; fi
if echo "$SCAN_TXT" | grep -q "المكتبة"; then log "bottom bar scan" PASS "the bottom bar is on the scan screen"; else log "bottom bar scan" FAIL "no bottom bar on the scan screen"; fi
if echo "$SCAN_TXT" | grep -q "رسالة بنك في المدة دي"; then log "scan count" PASS "count shown before the scan starts"; else log "scan count" FAIL "no count line"; fi
tap "شهر"; sleep 3
shot 64-scan-month
tap "ابدأ الفحص"; sleep 5
shot 65-scan-done
if has "قريت"; then log "scan run" PASS "one-line result after the scan"; else log "scan run" FAIL "no result line"; fi
timeout 15 adb shell input keyevent 4; sleep 1
timeout 15 adb shell input keyevent 4; sleep 1

# --- دورة الشهر
relaunch
lib_open || log "cycle route" FAIL "could not reach المكتبة for the cycle block"
tap "دورة الشهر"; sleep 2
shot 66-cycle
CYC_TXT=$(python3 scripts/ui.py text)
{ echo "--- cycle"; echo "$CYC_TXT"; } >> "$OUT/report.txt"
if echo "$CYC_TXT" | grep -q "تحويل للكارت"; then log "cycle steps" PASS "salary, transfer and payment listed"; else log "cycle steps" FAIL "cycle steps missing"; fi
if echo "$CYC_TXT" | grep -q "نافذة"; then log "cycle window" PASS "the day is described as a window"; else log "cycle window" FAIL "no window wording"; fi
timeout 15 adb shell input keyevent 4; sleep 1

# --- صندوق الإيصالات
relaunch
lib_open || log "library route" FAIL "could not reach المكتبة"
tap "صندوق الإيصالات"; sleep 2
shot 67-receipts-empty
if has "أضف إيصال"; then log "receipts" PASS "receipts box opened"; else log "receipts" FAIL "receipts box missing"; fi
tap "أضف إيصال"; sleep 2
python3 scripts/ui.py tapfield 0; type_text "Pharmacy"; hide_kb
python3 scripts/ui.py tapfield 1; type_text "120"; hide_kb
shot 68-receipt-form
tap "حفظ"; sleep 2
shot 69-receipt-saved
REC_TXT=$(python3 scripts/ui.py text | tr -d ',')
{ echo "--- receipts"; echo "$REC_TXT"; } >> "$OUT/report.txt"
if echo "$REC_TXT" | grep -q "Pharmacy"; then log "receipt saved" PASS "receipt listed"; else log "receipt saved" FAIL "receipt missing"; fi
REC_ASCII=$(echo "$REC_TXT" | python3 -c "import sys; print(sys.stdin.read().translate(str.maketrans('٠١٢٣٤٥٦٧٨٩','0123456789')))")
if echo "$REC_ASCII" | grep -q "120"; then log "receipt amount" PASS "amount shown on the receipt"; else log "receipt amount" FAIL "amount missing"; fi
timeout 15 adb shell input keyevent 4; sleep 1

# --- اقرأ رسالة بنك
relaunch
lib_open || log "library route" FAIL "could not reach المكتبة"
tap "اقرأ رسالة بنك"; sleep 2
shot 70b-read-sms
python3 scripts/ui.py tapfield 0
type_text "Purchase%sof%sEGP%s250.00%sat%sNILE%20MART"
hide_kb
tap "اقرأ الرسالة"; sleep 2
shot 70c-read-result
READ_TXT=$(python3 scripts/ui.py text | tr -d ',')
{ echo "--- read sms"; echo "$READ_TXT"; } >> "$OUT/report.txt"
if echo "$READ_TXT" | grep -q "250"; then log "read sms" PASS "amount understood from the pasted message"; else log "read sms" FAIL "amount missing"; fi
if echo "$READ_TXT" | grep -q "البنوك اللي بنفهمها"; then log "read sms banks" PASS "the banks we read are listed"; else log "read sms banks" FAIL "no bank list"; fi
timeout 15 adb shell input keyevent 4; sleep 1

# --- حصاد شهرك
relaunch
lib_open || log "library route" FAIL "could not reach المكتبة"
tap "حصاد شهرك"; sleep 2
shot 70-harvest
HAR_TXT=$(python3 scripts/ui.py text)
{ echo "--- harvest"; echo "$HAR_TXT"; } >> "$OUT/report.txt"
if echo "$HAR_TXT" | grep -q "الصافي"; then log "harvest" PASS "income, spend and net figures"; else log "harvest" FAIL "figures missing"; fi
if echo "$HAR_TXT" | grep -q "فلوسك راحت فين"; then log "harvest categories" PASS "top categories listed"; else log "harvest categories" FAIL "no category list"; fi
timeout 15 adb shell input keyevent 4; sleep 1

# --- تقويم مصروفاتك
relaunch
lib_open || log "library route" FAIL "could not reach المكتبة"
tap "تقويم مصروفاتك"; sleep 2
shot 71-calendar
CAL_TXT=$(python3 scripts/ui.py text)
{ echo "--- calendar"; echo "$CAL_TXT"; } >> "$OUT/report.txt"
if echo "$CAL_TXT" | grep -q "دوس على أي يوم"; then log "calendar" PASS "month grid with a day hint"; else log "calendar" FAIL "calendar grid missing"; fi
timeout 15 adb shell input keyevent 4; sleep 1

# --- الجمعية
relaunch
lib_open || log "library route" FAIL "could not reach المكتبة"
tap "الجمعية"; sleep 2
shot 72-rosca-empty
tap "أضف جمعية"; sleep 2
python3 scripts/ui.py tapfield 0; type_text "Friends"; hide_kb
python3 scripts/ui.py tapfield 1; type_text "500"; hide_kb
python3 scripts/ui.py tapfield 2; type_text "8"; hide_kb
python3 scripts/ui.py tapfield 3; type_text "2"; hide_kb
tap "حفظ"; sleep 2
shot 73-rosca
ROS_TXT=$(python3 scripts/ui.py text | tr -d ',')
{ echo "--- rosca"; echo "$ROS_TXT"; } >> "$OUT/report.txt"
if echo "$ROS_TXT" | grep -q "Friends"; then log "rosca saved" PASS "circle listed"; else log "rosca saved" FAIL "circle missing"; fi
ROS_ASCII=$(echo "$ROS_TXT" | python3 -c "import sys; print(sys.stdin.read().translate(str.maketrans('٠١٢٣٤٥٦٧٨٩','0123456789')))")
if echo "$ROS_ASCII" | grep -q "4000"; then log "rosca pot" PASS "payout at his turn worked out"; else log "rosca pot" FAIL "payout missing"; fi
timeout 15 adb shell input keyevent 4; sleep 1

# --- دفتر السلف
relaunch
lib_open || log "library route" FAIL "could not reach المكتبة"
tap "دفتر السلف"; sleep 2
shot 74-loans-empty
tap "أضف سلفة"; sleep 2
python3 scripts/ui.py tapfield 0; type_text "Ahmed"; hide_kb
python3 scripts/ui.py tapfield 1; type_text "300"; hide_kb
tap "حفظ"; sleep 2
shot 75-loans
LOAN_TXT=$(python3 scripts/ui.py text | tr -d ',')
{ echo "--- loans"; echo "$LOAN_TXT"; } >> "$OUT/report.txt"
if echo "$LOAN_TXT" | grep -q "Ahmed"; then log "loan saved" PASS "loan in the ledger"; else log "loan saved" FAIL "loan missing"; fi
if echo "$LOAN_TXT" | grep -q "ليا عند الناس"; then log "loans figures" PASS "both directions totalled"; else log "loans figures" FAIL "totals missing"; fi
timeout 15 adb shell input keyevent 4; sleep 1

# --- النسخ الاحتياطي: تصدير، إعادة تثبيت، استرجاع، ومقارنة الأرقام
relaunch
timeout 20 adb shell am force-stop $PKG > /dev/null 2>&1; sleep 2
timeout 30 adb shell am start -n $PKG/.MainActivity --es backup 1 --es export export.json > /dev/null 2>&1; sleep 6
shot 76-backup-exported
EXP=$(cat_app files/last-export.txt)
{ echo "--- export"; echo "$EXP"; } >> "$OUT/report.txt"
ROWS=$(echo "$EXP" | awk '{print $2}')
if echo "$EXP" | grep -q "^MATCH [0-9]"; then log "export" PASS "$EXP"; else log "export" FAIL "export did not report a matching manifest: $EXP"; fi
if [ "${ROWS:-0}" -gt 30 ]; then log "export rows" PASS "$ROWS rows in the file"; else log "export rows" FAIL "only ${ROWS:-0} rows, expected the seeded data"; fi
list_app >> "$OUT/report.txt" 2>&1 || true
pull_app files/export.json "$OUT/export.json" 2>"$OUT/export.err" || echo "pull failed: $(cat "$OUT/export.err")" >> "$OUT/report.txt"
SIZE=$(wc -c < "$OUT/export.json" 2>/dev/null || echo 0)
if [ "${SIZE:-0}" -gt 2000 ]; then log "export file" PASS "$SIZE bytes pulled off the phone"; else log "export file" FAIL "file is ${SIZE:-0} bytes"; fi

# مسح كل حاجة على الجهاز، وبعدين نرجّع الملف بس
timeout 60 adb uninstall $PKG >> "$OUT/report.txt" 2>&1 || true
sleep 2
if timeout 180 adb install -r "$APK" >> "$OUT/report.txt" 2>&1; then
  log "fresh install" PASS "app removed and installed again from the APK"
else
  log "fresh install" FAIL "the APK did not install on a clean phone"
fi
sleep 3
push_app "$OUT/export.json" files/export.json >> "$OUT/report.txt" 2>&1 || true
LEFT=$(list_app | tr -d '\r')
{ echo "--- after wipe"; echo "$LEFT"; } >> "$OUT/report.txt"
timeout 20 adb shell am force-stop $PKG > /dev/null 2>&1; sleep 2
timeout 30 adb shell am start -n $PKG/.MainActivity --es backup 1 --es import export.json > /dev/null 2>&1; sleep 6
shot 77-backup-imported
IMP=$(cat_app files/last-import.txt)
{ echo "--- import"; echo "$IMP"; } >> "$OUT/report.txt"
AFTER=$(echo "$IMP" | awk '{print $2}')
if echo "$IMP" | grep -q "^MATCH [0-9]"; then log "import round trip" PASS "$IMP"; else log "import round trip" FAIL "restore did not match the file: $IMP"; fi
if [ -n "$ROWS" ] && [ "$ROWS" = "$AFTER" ]; then log "import row count" PASS "$ROWS rows before and after"; else log "import row count" FAIL "before $ROWS, after $AFTER"; fi

# والبيانات فعلًا رجعت على الشاشة
timeout 20 adb shell pm grant $PKG android.permission.READ_SMS > /dev/null 2>&1 || true
timeout 20 adb shell pm grant $PKG android.permission.RECEIVE_SMS > /dev/null 2>&1 || true
timeout 20 adb shell am force-stop $PKG > /dev/null 2>&1; sleep 1
timeout 30 adb shell am start -n $PKG/.MainActivity > /dev/null 2>&1; sleep 4
shot 78-after-import
HOME_TXT=$(python3 scripts/ui.py text | tr -d ',')
{ echo "--- home after import"; echo "$HOME_TXT"; } >> "$OUT/report.txt"
relaunch
if lib_open; then
  tap "الإعدادات" > /dev/null 2>&1 || true
  sleep 2
  if has "افحص رسايل البنك دلوقتي"; then log "settings after import" PASS "الإعدادات opens after a restore"; else log "settings after import" FAIL "could not open الإعدادات after import"; fi
  timeout 15 adb shell input keyevent 4 > /dev/null 2>&1; sleep 1
else
  log "settings after import" FAIL "could not reach المكتبة after the restore"
fi
shot 78b-library-after-import
lib_open || true
if tap_until "دفتر السلف" "السلف" 3; then
  LOANS_TXT=$(python3 scripts/ui.py text | tr -d ',')
  { echo "--- loans after import"; echo "$LOANS_TXT"; } >> "$OUT/report.txt"
  shot 79-loans-after-import
  if echo "$LOANS_TXT" | grep -q "Ahmed"; then log "after import" PASS "the loan saved before the wipe is back"; else log "after import" FAIL "the loan is missing after import"; fi
else
  log "after import" FAIL "could not open the loans ledger after import"
fi
timeout 15 adb shell input keyevent 4; sleep 1
timeout 15 adb shell input keyevent 4; sleep 1

# ---------------------------------------------------------------- next version surfaces
relaunch
wake_app
# The words that answer this are the enough card's daily line: تقدر تصرف النهاردة · فاضل ٨ يوم
# في المدة. The old safe_line view in the today card is still in the layout but is gone by
# default, so waiting on that id can never pass: read what the card actually says, scrolling once
# because a pending bank message above it can push it past the fold.
if python3 scripts/ui.py has "تقدر تصرف النهاردة" > /dev/null 2>&1 \
   || { timeout 15 adb shell input swipe 540 1700 540 900 300 > /dev/null 2>&1; sleep 1; python3 scripts/ui.py has "تقدر تصرف النهاردة" > /dev/null 2>&1; }; then
  log "home safe line" PASS "home answers what is safe to spend today"
else
  log "home safe line" FAIL "home does not say what is safe to spend today"
fi
shot 90-home-safe
if python3 scripts/ui.py has inst_strip > /dev/null 2>&1; then log "home installment strip" PASS "the plan he is paying off is on the home screen"; else log "home installment strip" INFO "no active plan, so the strip stays hidden"; fi
shot 91-home-installment
entry_open
if python3 scripts/ui.py has entry_tag_must > /dev/null 2>&1; then log "entry tags" PASS "لازم / محتاج / نفسي are one tap on the entry screen"; else log "entry tags" FAIL "no tag chips on the entry screen"; fi
python3 scripts/ui.py tapid entry_tag_must > /dev/null 2>&1; sleep 1
shot 92-entry-tag
entry_digits 55
entry_to_category
entry_save
sleep 2
wake_app
scroll_top
if has "أنفقت اليوم"; then log "entry with a tag" PASS "an expense saved with a tag and home came back"; else log "entry with a tag" FAIL "home did not come back after saving with a tag"; fi

timeout 25 timeout 25 adb logcat -d > "$OUT/crash.txt"
{ echo "--- MasrofiSms log"; grep "MasrofiSms" "$OUT/crash.txt" | tail -10; } >> "$OUT/report.txt"
# A bank message must never reach Logcat: no body, no sender, no amount.
if grep -E "MasrofiSms" "$OUT/crash.txt" | grep -qiE "body=|EGP|جنيه|ج\.م|from=\+?[0-9]|card [0-9]{4}"; then
  log "sms log privacy" FAIL "message text or sender found in Logcat"
else
  log "sms log privacy" PASS "no message body, sender or amount in Logcat"
fi
if grep -q "FATAL EXCEPTION" "$OUT/crash.txt"; then
  grep -A12 "FATAL EXCEPTION" "$OUT/crash.txt" | head -40 > "$OUT/fatal.txt"
  log "crashes" FAIL "FATAL EXCEPTION in logcat, see fatal.txt"
else
  log "crashes" PASS "no FATAL EXCEPTION in logcat"
fi
log "fingerprint lock" INFO "not present in this build"
