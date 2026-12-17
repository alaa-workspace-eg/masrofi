#!/usr/bin/env bash
# What is actually inside the APK.
#
# The reason this exists: an owner-specific starter-accounts.json was gitignored, so CI never saw
# it, but it still sat in app/src/main/assets/ and was packed into the artifact that got installed.
# A gitignored file is invisible to a clean clone and perfectly visible to a local build, so the
# only honest check is to look inside the finished APK.
#
# Usage: bash scripts/apk-audit.sh path/to/app.apk
# Exits non-zero if anything is inside that does not belong in the product.
set -u

APK=${1:-}
if [ -z "$APK" ] || [ ! -f "$APK" ]; then
  echo "usage: bash scripts/apk-audit.sh path/to/app.apk"
  exit 2
fi

# Every asset the product ships. Anything else in assets/ is a stray.
ALLOW_ASSETS="Cairo-Bold.ttf Cairo-Regular.ttf Cairo-SemiBold.ttf catalogue.json sms_patterns.json licenses/OFL-Cairo.txt"

fail=0
list=$(unzip -Z1 "$APK" | sort)
total=$(echo "$list" | wc -l)
echo "--- $APK"
echo "--- files inside: $total"

echo "--- assets"
for f in $(echo "$list" | grep '^assets/' || true); do
  rel=${f#assets/}
  case " $ALLOW_ASSETS " in
    *" $rel "*) echo "ok     $f" ;;
    *) echo "STRAY  $f"; fail=1 ;;
  esac
done

echo "--- product parts"
for part in classes.dex resources.arsc AndroidManifest.xml; do
  if echo "$list" | grep -qx "$part"; then echo "ok     $part"; else echo "MISSING $part"; fail=1; fi
done

echo "--- owner files and keys"
hits=$(echo "$list" | grep -Ei 'starter-accounts|\.jks$|\.keystore$|signing-notes|\.env$|keystore' || true)
if [ -n "$hits" ]; then
  echo "$hits" | sed 's/^/STRAY  /'
  fail=1
else
  echo "ok     no owner file, no key material"
fi

echo "--- signature files"
echo "$list" | grep '^META-INF/' | sed 's/^/ok     /' || echo "ok     none (unsigned)"

if [ "$fail" = 0 ]; then
  echo "AUDIT PASS: only product files are inside"
else
  echo "AUDIT FAIL: something in this APK does not belong in the product"
fi
exit $fail
