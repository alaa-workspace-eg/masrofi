#!/usr/bin/env bash
# The photograph pass: open every screen the app can reach, then on each one press the controls a
# person would press and photograph what opens. A screen, a dialog, a sheet, a picker or a form
# only counts once it has been photographed here and looked at afterwards.
#
# This is not a test and it asserts almost nothing. It produces pictures plus a log of what was
# pressed and what appeared, so the judgement happens on the pictures.
cd "$(dirname "$0")/.." || exit 1
OUT=${OUT:-out}
mkdir -p "$OUT"
source scripts/emu-head.sh

LOG="$OUT/photos.txt"
: > "$LOG"
p() { echo "$*" >> "$LOG"; }

# A photograph, with its size, so an empty or half-drawn frame shows up in the log as well.
photo() { # name
  sleep 0.7
  timeout 25 adb exec-out screencap -p > "$OUT/$1.png" 2>/dev/null || true
  p "photo|$1|$(wc -c < "$OUT/$1.png" 2>/dev/null || echo 0)"
}

open_screen() { # activity
  timeout 30 adb shell am force-stop "$PKG" > /dev/null 2>&1
  timeout 30 adb shell am start -n "$PKG/.$1" > /dev/null 2>&1
  sleep 3.5
}

tap_one() { # label, or #id
  if [ "${1:0:1}" = "#" ]; then python3 scripts/ui.py tapid "${1:1}" > /dev/null 2>&1
  else python3 scripts/ui.py tap "$1" > /dev/null 2>&1; fi
}

first_row() { # activity -> the first clickable that is neither the bar nor a text field
  open_screen "$1"
  python3 scripts/ui.py clickables 2>/dev/null | grep -v '^nav_' \
    | grep -v 'EditText\|AutoComplete' \
    | awk -F'|' 'NF>1 && $1!="" {print $1; exit}'
}

# Every screen the app can open on its own, and the words that prove it arrived.
SCREENS=(
  "MainActivity|الرئيسية"
  "TransactionsActivity|المعاملات"
  "PlanActivity|الخطة"
  "LibraryActivity|المكتبة"
  "AccountsActivity|الحسابات"
  "PendingActivity|تأكيد"
  "AddActivity|مصروف"
  "AddAccountActivity|بنك"
  "PaymentsActivity|الاشتراكات"
  "SubscriptionsActivity|اشتراك"
  "InstallmentsActivity|أقساط"
  "IncomeActivity|دخل"
  "RecurringActivity|متكرر"
  "SettingsActivity|رسايل البنك"
  "SmsSettingsActivity|رسائل البنك"
  "ScanActivity|افحص"
  "CycleActivity|دورة"
  "ReceiptsActivity|إيصال"
  "HarvestActivity|حصاد"
  "CalendarActivity|تقويم"
  "RoscaActivity|جمعية"
  "LoansActivity|سلف"
  "BackupActivity|نسخة"
  "UnreadableActivity|مش مفهومة"
  "ReadBankSmsActivity|رسالة بنك"
  "CategoryActivity|الفئات"
  "ReminderActivity|تنبيه"
  "ReportScheduleActivity|مواعيد"
  "CardActivity|كارت"
  "CashCountActivity|جرد"
  "GoalFormActivity|هدف"
  "PlanFormActivity|بند"
)

# The demo data goes in before anything is photographed: a screen photographed empty says nothing
# about the screen. Every figure in it is invented, and it only exists in a debug build.
timeout 30 adb shell am force-stop "$PKG" > /dev/null 2>&1
sleep 1
timeout 30 adb shell am start -n "$PKG/.MainActivity" --ez seed_demo true > /dev/null 2>&1
sleep 8

# The hero figure on home has come out as empty boxes in every photograph taken straight after a
# launch, and rendered correctly in a photograph taken after the screen had been used. So home gets
# a second picture fifteen seconds later: that tells a first-frame artefact apart from a real one.
timeout 30 adb shell am start -n "$PKG/.MainActivity" > /dev/null 2>&1
sleep 15
photo "s-MainActivity-settled"
# The face comparison sheet: the figure at 40sp and the paragraph that garbles, in three faces.
timeout 30 adb shell am start -n "$PKG/.HeroProbeActivity" > /dev/null 2>&1
sleep 4
photo "face-sheet"
python3 scripts/ui.py text > "$OUT/text-face-sheet.txt" 2>/dev/null
python3 scripts/ui.py text > "$OUT/text-MainActivity-settled.txt" 2>/dev/null

echo "== phase A: every screen"
for row in "${SCREENS[@]}"; do
  act=${row%%|*}
  marker=${row##*|}
  budget "screen $act"
  open_screen "$act"
  photo "s-$act"
  python3 scripts/ui.py text > "$OUT/text-$act.txt" 2>/dev/null
  if grep -q "$marker" "$OUT/text-$act.txt"; then
    p "screen|$act|opened"
  else
    p "screen|$act|DID NOT OPEN (no \"$marker\")"
  fi
done

# Phase B presses the controls on each screen and photographs whatever appears. Six per screen,
# text fields skipped (a caret moving is not a screen), the bottom bar skipped (its own checks
# cover it). A press that produces a frame identical to the screen it came from is thrown away
# and logged as no-change, so the pile of pictures is only things that actually opened.
echo "== phase B: what each press opens"
for row in "${SCREENS[@]}"; do
  act=${row%%|*}
  budget "controls on $act"
  open_screen "$act"
  python3 scripts/ui.py clickables 2>/dev/null \
    | grep -v '^nav_' \
    | grep -v 'EditText\|AutoComplete' \
    | awk -F'|' '!seen[$1 $2]++' | head -10 > "$OUT/controls-$act.txt"
  i=0
  while IFS='|' read -r id label cls checked cy; do
    [ -z "$id$label" ] && continue
    i=$((i + 1))
    budget "control ${id:-$label} on $act"
    open_screen "$act"
    if [ -n "$id" ]; then tap_one "#$id"; else tap_one "$label"; fi
    sleep 2
    name="d-$act-$i"
    photo "$name"
    focus=$(timeout 10 adb shell dumpsys window 2>/dev/null | grep -m1 mCurrentFocus | sed 's/.*u0 //; s/}.*//' | tr -d '\r')
    if cmp -s "$OUT/$name.png" "$OUT/s-$act.png"; then
      rm -f "$OUT/$name.png"
      p "press|$act|${id:-$label}|nothing opened|$focus"
    else
      p "press|$act|${id:-$label}|opened something|$focus"
      python3 scripts/ui.py text > "$OUT/text-$act-$i.txt" 2>/dev/null
    fi
  done < "$OUT/controls-$act.txt"
done

# Phase C is the second level, on the screens he named himself: the transaction he taps, the
# receipt photo, the restore confirmation, the seasonal month chooser.
echo "== phase C: the second level"
chain() { # name activity label... (a label may be #viewid)
  name=$1; shift; act=$1; shift
  budget "chain $name"
  open_screen "$act"
  photo "$name-0"
  i=0
  for lbl in "$@"; do
    i=$((i + 1))
    if tap_one "$lbl"; then
      sleep 2
      photo "$name-$i"
      p "chain|$name|tapped $lbl"
    else
      p "chain|$name|could not tap \"$lbl\""
      break
    fi
  done
  python3 scripts/ui.py text > "$OUT/text-$name.txt" 2>/dev/null
}

# The row containers carry no text, so the row is reached through the amount printed inside it.
chain_amount() { # name label...
  name=$1; shift
  budget "chain $name"
  open_screen TransactionsActivity
  python3 scripts/ui.py tapamount > "$OUT/tapamount-$name.txt" 2>&1
  sleep 2
  photo "$name-0"
  i=0
  for lbl in "$@"; do
    i=$((i + 1))
    if tap_one "$lbl"; then sleep 2; photo "$name-$i"; p "chain|$name|tapped $lbl"
    else p "chain|$name|could not tap \"$lbl\""; break; fi
  done
  python3 scripts/ui.py text > "$OUT/text-$name.txt" 2>/dev/null
}
chain_amount tx-open
chain_amount tx-edit "تعديل"
chain_amount tx-delete "حذف"

row=$(first_row ReceiptsActivity)
if [ -n "$row" ]; then
  chain receipt-open ReceiptsActivity "#$row" "افتح الصورة"
else
  p "chain|receipt|no receipt to tap on the receipts screen"
fi

# A real backup file first, so the restore has something to pick: the app saves one into
# Downloads through the system picker, then the same picker hands it back.
chain backup-save BackupActivity "احفظ نسخة" "Save"
# The picker opens on the file that was just saved, named masareefy-<stamp>: that row is the one
# to press, then the app asks before it writes anything.
chain backup-restore BackupActivity "رجّع نسخة" "masareefy"
# The seasonal card sits under the budget card, so the screen is scrolled to it before the button
# is pressed; without that the chain pressed nothing and photographed the top of the screen twice.
chain_scrolled() { # name activity label...
  name=$1; shift; act=$1; shift
  budget "chain $name"
  open_screen "$act"
  scroll_to_bottom
  photo "$name-0"
  i=0
  for lbl in "$@"; do
    i=$((i + 1))
    if tap_one "$lbl"; then sleep 2; photo "$name-$i"; p "chain|$name|tapped $lbl"
    else p "chain|$name|could not tap \"$lbl\""; break; fi
  done
  python3 scripts/ui.py text > "$OUT/text-$name.txt" 2>/dev/null
}
# The seasonal items live on the «نظرة عامة» tab of the plan screen, not further down the budget
# tab; scrolling alone found nothing there.
chain_scrolled seasonal PlanActivity "نظرة عامة" "إضافة بند موسمي" "الشهر"
chain_scrolled seasonal-b PlanActivity "نظرة عامة" "إضافة بند موسمي" "ديسمبر"
chain installments-add InstallmentsActivity "أضف قسط"
# The form scrolls itself when the keyboard or a picker closes; a frame caught mid-redraw draws
# one line on top of another. A second look after it settles says whether the note is really bad.
sleep 4
photo "installments-add-settled"
python3 scripts/ui.py text > "$OUT/text-installments-add-settled.txt" 2>/dev/null

# Phase D: the same home screen from the other side of the budget. The line under the amount has
# two states and both have to be read, so the demo data gets one more invented salary first.
echo "== phase D: home inside the budget"
budget "home inside budget"
timeout 30 adb shell am force-stop $PKG > /dev/null 2>&1
timeout 30 adb shell am start -n "$PKG/.MainActivity" --ez seed_demo true --el seed_extra_income 2000000 --el seed_budget 500000 > /dev/null 2>&1
sleep 7
photo "s-MainActivity-inside-budget"
python3 scripts/ui.py text > "$OUT/text-MainActivity-inside-budget.txt" 2>/dev/null

# Phase E: one real expense through the app's own form, then home again. The hero figure has come
# out as empty boxes when it reads zero and as digits when it reads a real amount, so this puts a
# real amount on it and photographs the same view, plus a transaction row the chains can open.
echo "== phase E: an expense, then home"
budget "entry"
relaunch
entry_open
entry_digits 50
entry_to_category
tap "بقالة" > /dev/null 2>&1 || true
sleep 1
entry_save
sleep 2
photo "s-MainActivity-after-expense"
python3 scripts/ui.py text > "$OUT/text-MainActivity-after-expense.txt" 2>/dev/null
open_screen TransactionsActivity
photo "s-TransactionsActivity-after-expense"
python3 scripts/ui.py text > "$OUT/text-TransactionsActivity-after-expense.txt" 2>/dev/null
row=$(python3 scripts/ui.py clickables 2>/dev/null | grep -v '^nav_' | grep -v 'EditText\|AutoComplete' \
  | awk -F'|' 'NF>1 && $1!="" {print $1; exit}')
if [ -n "$row" ]; then
  echo "row|$row" >> "$LOG"
  tap_one "#$row"; sleep 2
  photo "tx-open"
  python3 scripts/ui.py text > "$OUT/text-tx-open.txt" 2>/dev/null
  if tap_one "تعديل"; then sleep 2; photo "tx-open-edit"; fi
  if tap_one "حذف"; then sleep 2; photo "tx-open-delete"; fi
fi

echo "== done: $(grep -c '^photo|' "$LOG") photographs, $(grep -c '|nothing opened' "$LOG") presses that opened nothing"

# Phase M: clean frames for the marketing video. Invented demo data, real figures on screen (the
# eye toggle is cleared), full resolution, one screenshot per screen with nothing else touched.
echo "== phase M: marketing frames"
budget "marketing"
timeout 30 adb shell am force-stop $PKG > /dev/null 2>&1
timeout 30 adb shell am start -n "$PKG/.MainActivity" --ez seed_demo true --ez show_amounts true > /dev/null 2>&1
sleep 7
photo "m-home"
for act in AddActivity HarvestActivity InstallmentsActivity PendingActivity TransactionsActivity; do
  timeout 30 adb shell am start -n "$PKG/.$act" --ez show_amounts true > /dev/null 2>&1
  sleep 4
  photo "m-$act"
done
