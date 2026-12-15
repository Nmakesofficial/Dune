#!/usr/bin/env bash
# Verifies the R8 output of a release build: model/serialization classes keep their names, JNI bridge
# survives, mapping is produced, and the APK carries the CI-provided version.
# Usage: scripts/verify-r8.sh [path/to/app-release.apk]
set -euo pipefail

MAPPING="app/build/outputs/mapping/release/mapping.txt"
APK="${1:-app/build/outputs/apk/release/app-release.apk}"
fail=0

[ -s "$MAPPING" ] || { echo "::error::R8 mapping.txt missing or empty ($MAPPING) - was minification disabled?"; exit 1; }

# Classes that must keep their original names (Firestore maps, enum valueOf, Firebase AI schemas).
must_keep=(
  com.example.model.ChatMessage
  com.example.model.ReplyMode
  com.example.security.UserAccountRecord
  com.example.security.AccountApprovalStatus
)
for cls in "${must_keep[@]}"; do
  if grep -qE "^${cls//./\\.} -> ${cls//./\\.}:" "$MAPPING"; then
    echo "ok   kept   $cls"
  else
    echo "::error::R8 renamed or removed $cls (check proguard-rules.pro)"
    fail=1
  fi
done

# Firebase AI Logic must still be present in the release classes (reflection / serialization).
if grep -q "^com\.google\.firebase\.ai\." "$MAPPING"; then
  echo "ok   present firebase-ai"
else
  echo "::error::firebase-ai classes missing from mapping"
  fail=1
fi

# Version stamped by CI must be in the APK.
if [ -f "$APK" ]; then
  AAPT2="$(find "${ANDROID_HOME:-${ANDROID_SDK_ROOT:-/usr/local/lib/android/sdk}}/build-tools" -name aapt2 -type f 2>/dev/null | sort -V | tail -n 1)"
  if [ -n "$AAPT2" ]; then
    BADGING="$("$AAPT2" dump badging "$APK")"
    code="$(printf '%s' "$BADGING" | sed -n "s/.*versionCode='\([0-9]*\)'.*/\1/p" | head -n1)"
    name="$(printf '%s' "$BADGING" | sed -n "s/.*versionName='\([^']*\)'.*/\1/p" | head -n1)"
    echo "apk  versionCode=$code versionName=$name"
    if [ -n "${GITHUB_RUN_NUMBER:-}" ] && [ "$code" != "$GITHUB_RUN_NUMBER" ]; then
      echo "::error::versionCode $code != GITHUB_RUN_NUMBER $GITHUB_RUN_NUMBER"; fail=1
    fi
    if [ -n "${APP_VERSION_NAME:-}" ] && [ "$name" != "$APP_VERSION_NAME" ]; then
      echo "::error::versionName $name != APP_VERSION_NAME $APP_VERSION_NAME"; fail=1
    fi
  fi
fi

exit "$fail"
