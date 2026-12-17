#!/usr/bin/env bash
# Walk the app the way a person would: open every screen, look at it, and press every control on it
# that is wired to anything. What each press did is written down, and a press that changes nothing
# is a dead button.
#
# This is deliberately not the test suite. The suite proves the flows it already knows; this walks
# into every screen the app can open and reports what is actually there.
cd "$(dirname "$0")/.." || exit 1
OUT=${OUT:-out}
mkdir -p "$OUT"
source scripts/emu-head.sh

WALK="$OUT/walk.txt"
: > "$WALK"
w() { echo "$*" >> "$WALK"; }

# Every id the app wires to a click listener: the controls that claim to do something.
python3 - > "$OUT/wired-ids.txt" <<'PY'
import glob, re
ids = set()
for f in glob.glob('app/src/main/java/eg/alaa/masareefy/*.java'):
    src = open(f, encoding='utf-8').read()
    for m in re.finditer(r'findViewById\(R\.id\.([a-z0-9_]+)\)\s*\)?\s*\.\s*setOnClickListener', src):
        ids.add(m.group(1))
    bound = {}
    for m in re.finditer(r'\b(\w+)\s*=\s*(?:\([^)]*\)\s*)?\w*\.?findViewById\(R\.id\.([a-z0-9_]+)\)', src):
        bound[m.group(1)] = m.group(2)
    for m in re.finditer(r'\b(\w+)\s*\.\s*setOnClickListener', src):
        if m.group(1) in bound:
            ids.add(bound[m.group(1)])
    for m in re.finditer(r'setOnClickListener\(R\.id\.([a-z0-9_]+)', src):
        ids.add(m.group(1))
print("\n".join(sorted(ids)))
PY
w "wired controls: $(wc -l < "$OUT/wired-ids.txt")"

# Every screen the app can open on its own, and the words that prove it arrived.
SCREENS=(
  "MainActivity|الرئيسية"
  "TransactionsActivity|كل المعاملات"
  "PlanActivity|الخطة"
  "LibraryActivity|المكتبة"
  "AccountsActivity|صافي الثروة"
  "PendingActivity|حاجات محتاجة تأكيد"
  "AddActivity|مصروف"
  "AddAccountActivity|بنك"
  "PaymentsActivity|الاشتراكات والأقساط"
  "SubscriptionsActivity|اشتراك"
  "InstallmentsActivity|أقساط"
  "IncomeActivity|راتبك ودخلك"
  "RecurringActivity|متكرر"
  "SettingsActivity|افحص رسايل البنك"
  "SmsSettingsActivity|رسائل البنك"
  "ScanActivity|افحص رسايل البنك"
  "CycleActivity|دورة الشهر"
  "ReceiptsActivity|صندوق الإيصالات"
  "HarvestActivity|حصاد شهرك"
  "CalendarActivity|تقويم مصروفاتك"
  "RoscaActivity|الجمعية"
  "LoansActivity|دفتر السلف"
  "BackupActivity|نسخة"
  "UnreadableActivity|رسايل مش مفهومة"
  "ReadBankSmsActivity|اقرأ رسالة بنك"
  "CategoryActivity|الفئات"
  "ReminderActivity|تنبيه المصروف"
  "ReportScheduleActivity|مواعيد"
  "CardActivity|كارت"
  "CashCountActivity|جرد"
  "GoalFormActivity|هدف"
)

open_screen() { # activity
  timeout 30 adb shell am force-stop $PKG > /dev/null 2>&1
  timeout 30 adb shell am start -n "$PKG/.$1" > /dev/null 2>&1
  sleep 3
}

for row in "${SCREENS[@]}"; do
  act=${row%%|*}
  marker=${row##*|}
  open_screen "$act"
  shot "walk-$act"
  TXT=$(python3 scripts/ui.py text 2>/dev/null)
  { echo "=== $act"; echo "$TXT"; } >> "$WALK"
  if ! echo "$TXT" | grep -q "$marker"; then
    w "screen|$act|FAIL|did not open; the screen does not say \"$marker\""
    continue
  fi
  w "screen|$act|PASS|opened"
  # Everything the screen itself reports as pressable, except the four bar slots: those are driven
  # by their own pixel taps (they report no geometry) and are proven by the bar checks.
  python3 scripts/ui.py clickables 2>/dev/null \
    | grep -v '^nav_home|\|^nav_tx|\|^nav_plan|\|^nav_library|' \
    | awk -F'|' '!seen[$0]++' | head -16 > "$OUT/walk-controls.txt"
  while IFS='|' read -r id label; do
    [ -z "$id$label" ] && continue
    before=$(python3 scripts/ui.py text 2>/dev/null | md5sum | cut -d' ' -f1)
    if [ -n "$id" ]; then
      python3 scripts/ui.py tapid "$id" > /dev/null 2>&1
    else
      python3 scripts/ui.py tap "$label" > /dev/null 2>&1
    fi
    sleep 2
    after=$(python3 scripts/ui.py text 2>/dev/null | md5sum | cut -d' ' -f1)
    focus=$(timeout 10 adb shell dumpsys window 2>/dev/null | grep -m1 mCurrentFocus \
      | sed 's/.*u0 //; s/}.*//' | tr -d '\r')
    if [ "$before" = "$after" ]; then
      w "control|$act|${id:-$label}|NO CHANGE|$focus"
    else
      w "control|$act|${id:-$label}|changed|$focus"
    fi
    open_screen "$act"
  done < "$OUT/walk-controls.txt"
done

w "walk done"
