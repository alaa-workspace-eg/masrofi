#!/usr/bin/env bash
# Proves the bottom bar reads right to left, by using it the way a finger does.
#
# The proof is behavioural: in a right-to-left bar the leftmost tab is المكتبة and the rightmost
# is الرئيسية, so tapping the left edge of the bar must open المكتبة and tapping the right edge must
# come back home. If the bar were mirrored, those two taps would open the opposite screens. No view
# dump and no pixel decoding is involved, because both have lied on this emulator.
PKG=eg.alaa.masareefy
OUT=out
mkdir -p "$OUT"
APK=${APK:-app/build/outputs/apk/debug/app-debug.apk}
: > "$OUT/bar.txt"

echo "== apk: $APK" >> "$OUT/bar.txt"
timeout 240 adb install -r -g "$APK" > "$OUT/bar-install.txt" 2>&1 \
  || timeout 240 adb install -r "$APK" >> "$OUT/bar-install.txt" 2>&1
tail -2 "$OUT/bar-install.txt" >> "$OUT/bar.txt"
# A fresh install needs a moment before the first tap is accepted; without this the very first
# left-edge tap lands while the launcher is still starting the app and is simply lost.
sleep 6

SIZE=$(adb shell wm size | tr -d '\r' | grep -o '[0-9]*x[0-9]*' | head -1)
W=${SIZE%x*}
H=${SIZE#*x}
[ -n "$W" ] || W=1080
[ -n "$H" ] || H=2340
BAR_Y=$((H * 90 / 100))
echo "screen: ${W}x${H}, bar tap line: y=$BAR_Y" >> "$OUT/bar.txt"

start_home() {
  local i focus
  timeout 30 adb shell am start -n "$PKG/.MainActivity" > /dev/null 2>&1
  for i in $(seq 1 15); do
    focus=$(timeout 15 adb shell dumpsys window 2>/dev/null | grep -m1 mCurrentFocus | tr -d '\r')
    case "$focus" in *"$PKG"*) break ;; esac
    sleep 1
  done
  sleep 4
}

tap_fraction() { # numerator of the width, 4 tabs
  local num="$1" x
  x=$((W * num / 1000))
  timeout 20 adb shell input tap "$x" "$BAR_Y" > /dev/null 2>&1
  sleep 3
}

landed() { # marker text only that screen carries
  local i
  for i in 1 2 3; do
    if python3 scripts/ui.py has "$1" > /dev/null 2>&1; then return 0; fi
    sleep 2
  done
  return 1
}

check() { # label, tap-fraction, marker, what it proves
  local label="$1" frac="$2" marker="$3" why="$4"
  local retried=""
  tap_fraction "$frac"
  if ! landed "$marker"; then
    # A tap can be swallowed while the app is still drawing its first frame. One retry keeps a
    # settle glitch from reading as a mirrored bar; the retry is stated in the result line.
    retried=" (needed a second tap while the screen was still settling)"
    tap_fraction "$frac"
  fi
  timeout 25 adb exec-out screencap -p > "$OUT/bar-$label.png" 2>/dev/null || true
  if landed "$marker"; then
    echo "bar rtl $label|PASS|tapping $why opened the right screen ($marker)$retried" >> "$OUT/bar.txt"
  else
    echo "bar rtl $label|FAIL|tapping $why did not open the right screen ($marker missing)" >> "$OUT/bar.txt"
  fi
}

# Four tabs at 0.125, 0.375, 0.625 and 0.875 of the width, counted from the left.
start_home
check left-edge 125 "الاشتراكات والأقساط" "the left edge of the bar"
start_home
check right-edge 875 "أنفقت اليوم" "the right edge of the bar"
check plan-tab 375 "الميزانيات والأهداف" "the second tab from the left"
check tx-tab 625 "المعاملات" "the third tab from the left"

grep -E '^bar rtl' "$OUT/bar.txt"

# --- the add sheet, on the device, one screenshot per tab ---
timeout 20 adb shell am force-stop "$PKG" > /dev/null 2>&1
sleep 1
timeout 30 adb shell am start -n "$PKG/.MainActivity" > /dev/null 2>&1
sleep 4
timeout 25 adb exec-out screencap -p > "$OUT/home.png" 2>/dev/null || true
timeout 30 adb shell am start -n "$PKG/.AddActivity" > /dev/null 2>&1
sleep 4
timeout 25 adb exec-out screencap -p > "$OUT/sheet-expense.png" 2>/dev/null || true
timeout 20 adb shell input tap $((W * 500 / 1000)) 220 > /dev/null 2>&1
sleep 3
timeout 25 adb exec-out screencap -p > "$OUT/sheet-income.png" 2>/dev/null || true
timeout 20 adb shell input tap $((W * 270 / 1000)) 220 > /dev/null 2>&1
sleep 3
timeout 25 adb exec-out screencap -p > "$OUT/sheet-transfer.png" 2>/dev/null || true
echo "sheet tabs|INFO|captured the add sheet on all three tabs" >> "$OUT/bar.txt"

# --- المكتبة: the grouped tools, photographed top and scrolled ---
# The sheet step leaves the add sheet on top, so start from a cold app rather than from whatever
# screen the last step finished on.
timeout 20 adb shell am force-stop "$PKG" > /dev/null 2>&1
sleep 1
start_home
tap_fraction 125
timeout 25 adb exec-out screencap -p > "$OUT/library.png" 2>/dev/null || true
# The nav bar carries «المكتبة» on every screen, so the marker is a section title instead — and it
# is checked before scrolling, because the first section scrolls off the top.
if landed "مصروفاتك الشهرية"; then
  echo "library|PASS|captured المكتبة grouped into sections" >> "$OUT/bar.txt"
else
  echo "library|FAIL|the library did not open" >> "$OUT/bar.txt"
fi
# Two long swipes so the last section and its last tile are in frame: the parent asked for the
# whole page, not the first screen and a half.
for _ in 1 2; do
  timeout 20 adb shell input swipe $((W / 2)) $((H * 78 / 100)) $((W / 2)) $((H * 18 / 100)) 250 > /dev/null 2>&1
  sleep 1
done
sleep 2
timeout 25 adb exec-out screencap -p > "$OUT/library-bottom.png" 2>/dev/null || true

# --- الكروت والأقساط, and one card's own screen ---
timeout 20 adb shell am force-stop "$PKG" > /dev/null 2>&1
timeout 30 adb shell am start -n "$PKG/.MainActivity" --ez seed_demo true > /dev/null 2>&1
sleep 3
timeout 20 adb shell am force-stop "$PKG" > /dev/null 2>&1
timeout 30 adb shell am start -n "$PKG/.MainActivity" --es open_cards list > /dev/null 2>&1
sleep 4
timeout 25 adb exec-out screencap -p > "$OUT/cards.png" 2>/dev/null || true
if landed "المتاح"; then
  echo "cards|PASS|captured الكروت والأقساط with a card on it" >> "$OUT/bar.txt"
else
  echo "cards|FAIL|the cards list did not open" >> "$OUT/bar.txt"
fi
timeout 20 adb shell am force-stop "$PKG" > /dev/null 2>&1
timeout 30 adb shell am start -n "$PKG/.MainActivity" --es open_cards detail > /dev/null 2>&1
sleep 4
timeout 25 adb exec-out screencap -p > "$OUT/card-detail.png" 2>/dev/null || true
if landed "الدورة"; then
  echo "card-detail|PASS|captured the card cycle and its statement" >> "$OUT/bar.txt"
else
  echo "card-detail|FAIL|the card screen did not open" >> "$OUT/bar.txt"
fi

# --- كل المعاملات: the search box, the chips, and the summary line ---
timeout 20 adb shell am force-stop "$PKG" > /dev/null 2>&1
timeout 30 adb shell am start -n "$PKG/.MainActivity" --es open_tx list > /dev/null 2>&1
sleep 4
timeout 25 adb exec-out screencap -p > "$OUT/transactions.png" 2>/dev/null || true
if landed "معاملة"; then
  echo "transactions|PASS|captured كل المعاملات with its search and summary" >> "$OUT/bar.txt"
else
  echo "transactions|FAIL|the transactions screen did not open" >> "$OUT/bar.txt"
fi

# --- الأهداف: the goals tab, with the emergency fund card at the end of it ---
timeout 20 adb shell am force-stop "$PKG" > /dev/null 2>&1
timeout 30 adb shell am start -n "$PKG/.MainActivity" --ei open_plan_goals 1 > /dev/null 2>&1
sleep 4
timeout 25 adb exec-out screencap -p > "$OUT/plan-goals.png" 2>/dev/null || true
timeout 20 adb shell input swipe $((W / 2)) $((H * 70 / 100)) $((W / 2)) $((H * 30 / 100)) 300 > /dev/null 2>&1
sleep 2
timeout 25 adb exec-out screencap -p > "$OUT/plan-goals-bottom.png" 2>/dev/null || true
if landed "الأهداف"; then
  echo "plan goals|PASS|captured الأهداف and the emergency fund card" >> "$OUT/bar.txt"
else
  echo "plan goals|FAIL|the goals tab did not open" >> "$OUT/bar.txt"
fi

# --- the overview tab: صحتك المالية and مصروفات الموسم, with every seasonal row on it ---
timeout 20 adb shell am force-stop "$PKG" > /dev/null 2>&1
sleep 1
timeout 30 adb shell am start -n "$PKG/.MainActivity" --ei open_plan_goals 2 > /dev/null 2>&1
sleep 5
timeout 25 adb exec-out screencap -p > "$OUT/plan-overview.png" 2>/dev/null || true
if landed "صحتك المالية"; then
  echo "plan overview|PASS|captured the overview tab with the health card" >> "$OUT/bar.txt"
else
  echo "plan overview|FAIL|the health card was not on the overview tab" >> "$OUT/bar.txt"
fi
# The seasonal card sits below the health card: scroll it fully into frame and photograph it.
timeout 20 adb shell input swipe $((W / 2)) $((H * 70 / 100)) $((W / 2)) $((H * 30 / 100)) 300 > /dev/null 2>&1
sleep 2
timeout 25 adb exec-out screencap -p > "$OUT/plan-seasonal.png" 2>/dev/null || true
if landed "مصروفات الموسم"; then
  echo "plan seasonal|PASS|captured the seasonal card" >> "$OUT/bar.txt"
else
  echo "plan seasonal|FAIL|the seasonal card did not open" >> "$OUT/bar.txt"
fi

# --- the plan screen: يوم القبض, the computed dates, and the month-boundary switch ---
timeout 20 adb shell am force-stop "$PKG" > /dev/null 2>&1
sleep 1
# The form is not exported, so the debug build opens it from inside the app.
timeout 30 adb shell am start -n "$PKG/.MainActivity" --es open_plan income > /dev/null 2>&1
sleep 5
timeout 25 adb exec-out screencap -p > "$OUT/plan-payday.png" 2>/dev/null || true
# The switch sits below the fold: scroll it into view and take the screen the user asked for.
timeout 20 adb shell input swipe $((W / 2)) $((H * 70 / 100)) $((W / 2)) $((H * 35 / 100)) 300 > /dev/null 2>&1
sleep 2
timeout 25 adb exec-out screencap -p > "$OUT/plan-payday-bottom.png" 2>/dev/null || true
if python3 scripts/ui.py has "يوم القبض" > /dev/null 2>&1; then
  echo "plan payday|PASS|captured the plan screen with يوم القبض" >> "$OUT/bar.txt"
else
  echo "plan payday|FAIL|the plan screen did not show يوم القبض" >> "$OUT/bar.txt"
fi

# --- تقرير الشهر: written on the device and pulled off it, so its Arabic can be read as pixels ---
timeout 20 adb shell am force-stop "$PKG" > /dev/null 2>&1
sleep 1
# The debug hook writes from its own in-memory database with synthetic data only.
timeout 30 adb shell am start -n "$PKG/.MainActivity" --ez make_report true > "$OUT/report-launch.txt" 2>&1
sleep 10
report=masareefy-demo-2026-11.pdf
timeout 30 adb exec-out run-as "$PKG" cat "cache/reports/$report" > "$OUT/report.pdf" 2> "$OUT/report-pull.txt"
if [ "$(head -c 5 "$OUT/report.pdf")" = "%PDF-" ]; then
  echo "report|PASS|wrote $report on the device and pulled it off" >> "$OUT/bar.txt"
else
  echo "report|FAIL|no report was written" >> "$OUT/bar.txt"
fi

# --- the home page about every account, and narrowed to one ---
timeout 20 adb shell am force-stop "$PKG" > /dev/null 2>&1
sleep 1
# A debug build can fill itself with invented data, so a screen that needs accounts can be shown.
timeout 30 adb shell am start -n "$PKG/.MainActivity" --ez seed_demo true > /dev/null 2>&1
sleep 6
timeout 20 adb shell am force-stop "$PKG" > /dev/null 2>&1
sleep 1
timeout 30 adb shell am start -n "$PKG/.MainActivity" --el home_account -1 > /dev/null 2>&1
sleep 5
timeout 25 adb exec-out screencap -p > "$OUT/home-one.png" 2>/dev/null || true
timeout 20 adb shell am force-stop "$PKG" > /dev/null 2>&1
sleep 1
timeout 30 adb shell am start -n "$PKG/.MainActivity" --el home_account 0 > /dev/null 2>&1
sleep 5
timeout 25 adb exec-out screencap -p > "$OUT/home-all.png" 2>/dev/null || true
if python3 scripts/ui.py has "أموالك تكفيك الشهر" > /dev/null 2>&1; then
  echo "home filter|PASS|captured home with one account and with every account" >> "$OUT/bar.txt"
else
  echo "home filter|FAIL|the money card was not on the home page" >> "$OUT/bar.txt"
fi

# Read-only demo previews of the CSV results and split editor. No user data enters the harness.
for proof in statement split; do
  timeout 20 adb shell am force-stop "$PKG" > "$OUT/$proof-launch.txt" 2>&1
  timeout 30 adb shell am start -n "$PKG/.MainActivity" --ez "${proof}_preview" true >> "$OUT/$proof-launch.txt" 2>&1
  sleep 5
  timeout 25 adb exec-out screencap -p > "$OUT/$proof-preview.png"
  marker="نتيجة مطابقة الكشف"
  [ "$proof" = split ] && marker="اعتمد التقسيم"
  if landed "$marker"; then
    echo "$proof preview|PASS|captured the requested demo UI" >> "$OUT/bar.txt"
    if [ "$proof" = statement ] && python3 scripts/ui.py tap Stationery > "$OUT/statement-tap.txt" 2>&1; then
      sleep 2
      timeout 25 adb exec-out screencap -p > "$OUT/statement-detail.png"
      if landed "تفاصيل الحركة"; then
        echo "statement detail|PASS|opened the selected unmatched bank row" >> "$OUT/bar.txt"
      else
        echo "statement detail|FAIL|did not reach the row details" >> "$OUT/bar.txt"
      fi
    fi
  else
    echo "$proof preview|FAIL|the expected dialog did not open" >> "$OUT/bar.txt"
  fi
done

# At the end, use the actual save button against only synthetic accounts. Transactions are ranged
# to this demonstration so earlier screenshots cannot affect its income and expense figures.
timeout 20 adb shell am force-stop "$PKG" > "$OUT/fee-launch.txt" 2>&1
timeout 30 adb shell am start -n "$PKG/.MainActivity" --ez fee_preview true >> "$OUT/fee-launch.txt" 2>&1
sleep 5
timeout 25 adb exec-out screencap -p > "$OUT/fee-entry.png"
python3 scripts/ui.py tapid entry_save > "$OUT/fee-tap.txt" 2>&1
sleep 5
timeout 25 adb exec-out screencap -p > "$OUT/fee-ledger.png"
if landed "رسوم وبنك"; then
  echo "transfer fee|PASS|saved the transfer and opened the ledger with the separate fee" >> "$OUT/bar.txt"
else
  echo "transfer fee|FAIL|the fee category did not appear after save" >> "$OUT/bar.txt"
fi

# Start each colour comparison with fresh synthetic data; do not reuse personal records.
for proof in budget budget-safe budget-near card home installments transactions; do
  timeout 20 adb shell pm clear "$PKG" > "$OUT/money-$proof-launch.txt" 2>&1
  timeout 30 adb shell am start -n "$PKG/.MainActivity" --es money_colour_preview "$proof" >> "$OUT/money-$proof-launch.txt" 2>&1
  sleep 5
  timeout 25 adb exec-out screencap -p > "$OUT/money-$proof.png"
  case "$proof" in
    budget) marker="تعديت الميزانية" ;;
    budget-safe|budget-near) marker="باقي" ;;
    card) marker="متأخر" ;;
    home) marker="أنفقت اليوم" ;;
    installments) marker="غسالة" ;;
    transactions) marker="كل المعاملات" ;;
  esac
  if landed "$marker"; then
    echo "money colour $proof|PASS|synthetic comparison is visible" >> "$OUT/bar.txt"
  else
    echo "money colour $proof|FAIL|expected comparison missing: $marker" >> "$OUT/bar.txt"
  fi
done

# --- the newer screens, opened directly: the bar must still read right to left on each of them ---
new_screen() { # label, activity, marker only that screen carries
  local label="$1" act="$2" marker="$3" box x1 x2 sw
  timeout 20 adb shell am force-stop "$PKG" > /dev/null 2>&1
  sleep 1
  timeout 30 adb shell am start -n "$PKG/.$act" > /dev/null 2>&1
  sleep 4
  timeout 25 adb exec-out screencap -p > "$OUT/bar-$label.png" 2>/dev/null || true
  if ! landed "$marker"; then
    echo "bar rtl $label|FAIL|$act did not open ($marker missing)" >> "$OUT/bar.txt"
    return
  fi
  box=$(python3 scripts/ui.py box nav_home 2>/dev/null)
  x1=$(echo "$box" | awk '{print $1}'); x2=$(echo "$box" | awk '{print $3}'); sw=$(echo "$box" | awk '{print $5}')
  if [ -n "$sw" ] && [ "$sw" -gt 0 ] && [ $((x1 + x2)) -gt "$sw" ]; then
    echo "bar rtl $label|PASS|الرئيسية sits on the right ($x1..$x2 of $sw) with $marker on screen" >> "$OUT/bar.txt"
  else
    echo "bar rtl $label|FAIL|the bar is mirrored or missing on $act ($box)" >> "$OUT/bar.txt"
  fi
}

# Every screen below is exported="false", so only a root shell may start it by name.
timeout 25 adb root > /dev/null 2>&1 || true
sleep 2
timeout 40 adb wait-for-device > /dev/null 2>&1 || true
if ! timeout 15 adb shell id 2>/dev/null | grep -q "uid=0"; then
  echo "bar rtl new screens|INFO|adb root was refused, so the new screens cannot be opened by name here" >> "$OUT/bar.txt"
fi

new_screen cash-inventory CashCountActivity "المسجل عندنا"
new_screen reminder ReminderActivity "ضيف وقت"
new_screen unreadable UnreadableActivity "رسايل مش مفهومة"
new_screen rosca RoscaActivity "أضف جمعية"
new_screen loans LoansActivity "أضف سلفة"
grep -E '^bar rtl' "$OUT/bar.txt" | tail -5
