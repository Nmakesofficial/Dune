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

if ! adb shell pidof "$PKG" > /dev/null; then
  echo "::error::App process is not running after launch (crashed?)"
  adb logcat -d -t 300
  exit 1
fi

if adb logcat -d | grep -E "FATAL EXCEPTION|ClassNotFoundException|NoSuchMethodError|NoSuchFieldError|UnsatisfiedLinkError|AndroidRuntime: Shutting down" ; then
  echo "::error::Release build logged a fatal error / R8 runtime failure"
  exit 1
fi
echo "Release smoke test passed"
