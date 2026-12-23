#!/usr/bin/env bash
# Builds the debug APK and copies it to the repository root.
set -e
cd "$(dirname "$0")"
./gradlew assembleDebug
cp app/build/outputs/apk/debug/app-debug.apk musicbox.apk
echo "APK generado en $(pwd)/musicbox.apk"
