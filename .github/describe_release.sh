#!/usr/bin/env bash
# Leaves in dist/ what a release has: the APK and version.json, which the app reads to find updates.
# Usage: describe_release.sh <tag> <SHA-256 of the signing certificate>
set -euo pipefail
tag=$1
certificate=$2
tools=$(ls -d "$ANDROID_HOME"/build-tools/*/ | sort -V | tail -1)

mkdir -p dist
cp app/build/outputs/apk/release/app-release.apk dist/MusicBox.apk
java -jar "${tools}lib/apksigner.jar" verify --print-certs dist/MusicBox.apk | grep -q "SHA-256 digest: $certificate" ||
    { echo "The APK is not signed with the MusicBox key"; exit 1; }

IFS=. read -r major minor patch <<< "${tag#v}"
cat > dist/version.json <<JSON
{
  "versionCode": $((major * 10000 + minor * 100 + patch)),
  "versionName": "${tag#v}",
  "apkUrl": "https://github.com/Bejmo/MusicBox/releases/download/$tag/MusicBox.apk",
  "sha256": "$(sha256sum dist/MusicBox.apk | cut -d' ' -f1)"
}
JSON
cat dist/version.json
