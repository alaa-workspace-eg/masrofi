#!/usr/bin/env bash
# Mutation check for the parser: put a deliberate bug in, and require a test to catch it.
#
# A suite that stays green when the code is wrong is not proof of anything. Each mutation below
# breaks one rule the parser is built on, and the matching test has to fail. A mutation that
# survives means the rule is untested, and this script fails.
#
# Usage: scripts/mutate.sh [first] [last]   (1-based, inclusive; default all)
set -u
cd "$(dirname "$0")/.."

FIRST=${1:-1}
LAST=${2:-99}
WORK=$(mktemp -d)
trap 'git checkout -- app/src/main/java/eg/alaa/masareefy/SmsParser.java app/src/main/java/eg/alaa/masareefy/Fmt.java app/src/main/java/eg/alaa/masareefy/SmsIngest.java 2>/dev/null; rm -rf "$WORK"' EXIT

# file|python-old|python-new|test-class
MUTATIONS=(
'app/src/main/java/eg/alaa/masareefy/Fmt.java|s = s.replace('"'"'\u066C'"'"', '"'"','"'"');|s = s.replace('"'"'\u066C'"'"', '"'"' '"'"');|SmsAmountAndMaskTest'
'app/src/main/java/eg/alaa/masareefy/SmsParser.java|return d.length() == 4 ? d : "X" + d;|return d;|SmsAmountAndMaskTest'
'app/src/main/java/eg/alaa/masareefy/SmsParser.java|if (lastEnd >= 0) {|if (lastEnd > 1000000) {|SmsAmountAndMaskTest'
'app/src/main/java/eg/alaa/masareefy/SmsIngest.java|return expected != p.balanceCents;|return expected == p.balanceCents;|SmsBalanceMatchTest'
)

fail=0
i=0
for m in "${MUTATIONS[@]}"; do
  i=$((i + 1))
  if [ "$i" -lt "$FIRST" ] || [ "$i" -gt "$LAST" ]; then continue; fi
  IFS='|' read -r file old new test <<< "$m"
  cp "$file" "$WORK/keep"
  python3 - "$file" "$old" "$new" <<'PY'
import io, sys
path, old, new = sys.argv[1], sys.argv[2], sys.argv[3]
s = io.open(path, encoding='utf-8').read()
if old not in s:
    print("MUTATION NOT APPLIED: the source no longer contains the text")
    raise SystemExit(3)
io.open(path, 'w', encoding='utf-8').write(s.replace(old, new, 1))
PY
  if [ $? -eq 3 ]; then
    echo "mutation $i: SKIPPED (source moved)"
    cp "$WORK/keep" "$file"
    continue
  fi
  if env ANDROID_HOME=${ANDROID_HOME:-/downloads/toolchain/sdk} \
         JAVA_HOME=${JAVA_HOME:-/downloads/toolchain/jdk-17.0.21.1+2} \
         /downloads/toolchain/gradle-8.7/bin/gradle :app:testDebugUnitTest \
         --tests "*$test" --console=plain --offline -q > "$WORK/out" 2>&1; then
    echo "mutation $i: SURVIVED ($test stayed green) - the rule is not covered"
    fail=1
  else
    echo "mutation $i: caught by $test"
  fi
  cp "$WORK/keep" "$file"
done

exit $fail
