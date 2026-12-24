#!/usr/bin/env bash
# Builds the release APK and copies it to the repository root.
set -e
cd "$(dirname "$0")"
./gradlew assembleRelease
cp app/build/outputs/apk/release/app-release.apk musicbox.apk
echo "APK generado en $(pwd)/musicbox.apk"
