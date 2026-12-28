#!/usr/bin/env bash
# Installs the R8-minified, signed release APK on a running emulator, launches it and fails on
# a crash or on R8-typical runtime errors (missing classes/methods/JNI symbols).
set -euo pipefail

APK="${1:-app/build/outputs/apk/release/app-release.apk}"
PKG="com.nmakes.Dune"

adb install -r "$APK"
adb logcat -c
adb shell am start -W -n "$PKG/com.example.MainActivity"
sleep 25

PID="$(adb shell pidof "$PKG" | tr -d '\r' | awk '{print $1}' || true)"
if [ -z "$PID" ]; then
  echo "::error::App process is not running after launch (crashed?)"
  adb logcat -d -t 300
  exit 1
fi

# A crash followed by an automatic restart leaves a live process, so check the crash buffer too.
if adb logcat -b crash -d | grep -F "Process: $PKG"; then
  echo "::error::App crashed during the smoke test"
  adb logcat -b crash -d
  exit 1
fi

# Only this app's process: other emulator processes log unrelated errors.
APP_LOG="$(adb logcat -d --pid="$PID")"
PATTERN="FATAL EXCEPTION|NoSuchMethodError|NoSuchFieldError|UnsatisfiedLinkError"
PATTERN="$PATTERN|(ClassNotFoundException|NoClassDefFoundError).*com[./](example|nmakes)"
if grep -E "$PATTERN" <<< "$APP_LOG"; then
  echo "::error::Release build logged a fatal error / R8 runtime failure"
  exit 1
fi
echo "Release smoke test passed"
