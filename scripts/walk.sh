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
  budget "screen $act"
  open_screen "$act"
  shot "walk-$act"
  TXT=$(python3 scripts/ui.py text 2>/dev/null)
  { echo "=== $act"; echo "$TXT"; } >> "$WALK"
  if ! echo "$TXT" | grep -q "$marker"; then
    w "screen|$act|FAIL|did not open; the screen does not say \"$marker\""
    continue
  fi
  w "screen|$act|PASS|opened"
  # The bar's five slots report no geometry, so the middle one is tapped by position. What it
  # opens is a dialog window, which is not in the activity's own dump, so the screen text proves
  # nothing either way: the app logs one line when the slot's code runs, and that is the verdict.
  size=$(adb shell wm size 2>/dev/null | sed 's/.*: //' | tr -d '\r')
  wpx=${size%x*}; hpx=${size#*x}
  if [ -n "$wpx" ] && [ -n "$hpx" ]; then
    adb logcat -c > /dev/null 2>&1 || true
    timeout 10 adb shell input tap $((wpx / 2)) $((hpx - 190)) > /dev/null 2>&1 || true
    sleep 2
    if adb logcat -d -s masroofi-assistant 2>/dev/null | grep -q 'copy chars='; then
      w "aura|$act|listener ran|the middle slot's code executed and its sheet opened"
      timeout 10 adb shell input keyevent 4 > /dev/null 2>&1 || true
    else
      w "aura|$act|listener never ran|the middle slot did nothing when tapped"
    fi
    sleep 1
  fi
  # Everything the screen itself reports as pressable, except the four bar slots: those are driven
  # by their own pixel taps (they report no geometry) and are proven by the bar checks.
  python3 scripts/ui.py clickables 2>/dev/null \
    | grep -v '^nav_home|\|^nav_tx|\|^nav_aura|\|^nav_plan|\|^nav_library|' \
    | awk -F'|' '!seen[$0]++' | head -40 > "$OUT/walk-controls.txt"
  while IFS='|' read -r id label cls checked cy; do
    [ -z "$id$label" ] && continue
    budget "control ${id:-$label} on $act"
    press() {
      if [ -n "$id" ]; then python3 scripts/ui.py tapid "$id" > /dev/null 2>&1
      else python3 scripts/ui.py tap "$label" > /dev/null 2>&1; fi
    }
    # The words first, because that is cheap and catches almost every press. A row of chips is the
    # exception: choosing another period leaves every label identical and only fills in a different
    # chip, so a press with no text change gets one bounded look at the pixels before it is judged.
    snap() { python3 scripts/ui.py text 2>/dev/null | md5sum | cut -d' ' -f1; }
    pix() { timeout 12 adb exec-out screencap -p 2>/dev/null | md5sum | cut -d' ' -f1; }
    focus() { timeout 10 adb shell dumpsys window 2>/dev/null | grep -m1 mCurrentFocus \
      | sed 's/.*u0 //; s/}.*//' | tr -d '\r'; }
    # A text field is not a button: pressing it moves the caret, and the screen is right not to
    # change. It is recorded so a screen full of fields is not reported as a screen of dead taps.
    case "$cls" in
      *EditText*|*AutoComplete*)
        press; sleep 1
        w "field|$act|${id:-$label}|takes the caret, as a field should|$(focus)"
        open_screen "$act"; continue ;;
    esac
    before=$(snap)
    adb logcat -c > /dev/null 2>&1 || true
    press; sleep 2
    after=$(snap)
    # A switch keeps its state in an attribute, not in the words around it, so judge it by that
    # and then put it back the way it was found.
    case "$cls" in
      *Switch*|*CheckBox*|*RadioButton*|*ToggleButton*)
        now=$(python3 scripts/ui.py state "${id:-$label}" 2>/dev/null)
        if [ "$now" != "$checked" ]; then
          w "toggle|$act|${id:-$label}|flipped $checked -> $now and put back|$(focus)"
          press; sleep 1
        else
          w "toggle|$act|${id:-$label}|did not move|$(focus)"
        fi
        open_screen "$act"; continue ;;
    esac
    if [ "$before" != "$after" ]; then
      w "control|$act|${id:-$label}|changed|$(focus)"
      now=$(focus)
      case "$now" in
        *masareefy*) if [ "${now##*.}" != "$act" ]; then
            stext=$(python3 scripts/ui.py text 2>/dev/null | tr '|' ' ' | tr -s ' ')
            slines=$(echo "$stext" | tr ' ' '\n' | grep -c '.')
            if [ "${slines:-0}" -lt 6 ]; then
              w "screen-empty|$act|${id:-$label}|EMPTY|opened ${now##*.} with $slines words"
            fi
          fi ;;
      esac
      # If what opened is a dialog, it has to contain something: a dialog with a title and a
      # button and nothing else is the failure he hit three times.
      dlg=$(python3 scripts/ui.py dialog 2>/dev/null)
      case "$dlg" in
        dialog|*)
          dtexts=$(echo "$dlg" | cut -d'|' -f2)
          dclicks=$(echo "$dlg" | cut -d'|' -f3)
          timeout 20 adb exec-out screencap -p > "$OUT/dlg-$act-${id:-c}.png" 2>/dev/null || true
          if [ "${dtexts:-0}" -ge 3 ] || { [ "${dtexts:-0}" -ge 2 ] && [ "${dclicks:-0}" -ge 2 ]; }; then
            w "dialog|$act|${id:-$label}|has content ($dtexts texts, $dclicks pressable)"
          else
            w "dialog|$act|${id:-$label}|EMPTY|opened with $dtexts texts and $dclicks pressable rows: $(echo "$dlg" | cut -d'|' -f4-)"
          fi
          timeout 15 adb shell input keyevent 4 > /dev/null 2>&1 || true
          sleep 1
          open_screen "$act"
          continue ;;
      esac
    elif p1=$(pix); press; sleep 2; p2=$(pix); [ "$p1" != "$p2" ]; then
      # No word on the screen changed, so look at the picture: pressing it a second time puts a
      # chip back the way it was, and if the frame moved at all the control answers a press.
      w "control|$act|${id:-$label}|changed the picture|$(focus)"
    else
      # A tab or chip that is already the open one does nothing when pressed. Prove the row it
      # sits in is alive by pressing another member before calling this control dead.
      rowlive=0
      while IFS='|' read -r oid olabel ocls ochecked ocy; do
        [ "$oid$olabel" = "$id$label" ] && continue
        [ -z "$ocy" ] && continue
        [ -z "$cy" ] && continue
        d=$((ocy - cy)); [ "$d" -lt 0 ] && d=$((-d))
        [ "$d" -gt 45 ] && continue
        rbefore=$(snap)
        if [ -n "$oid" ]; then python3 scripts/ui.py tapid "$oid" > /dev/null 2>&1
        else python3 scripts/ui.py tap "$olabel" > /dev/null 2>&1; fi
        sleep 2
        if [ "$rbefore" != "$(snap)" ]; then rowlive=1; break; fi
      done < "$OUT/walk-controls.txt"
      if [ "$rowlive" = "1" ]; then
        w "control|$act|${id:-$label}|already open|the rest of its row responds"
      else
        w "control|$act|${id:-$label}|NO CHANGE|$(focus)"
      fi
    fi
    open_screen "$act"
  done < "$OUT/walk-controls.txt"
done

w "walk done"
